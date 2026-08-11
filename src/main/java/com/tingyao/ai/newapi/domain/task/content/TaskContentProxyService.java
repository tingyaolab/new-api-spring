package com.tingyao.ai.newapi.domain.task.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshResult;
import com.tingyao.ai.newapi.domain.task.refresh.TaskFetchRefreshService;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import java.io.IOException;
import java.util.Base64;
import org.springframework.stereotype.Service;

@Service
public class TaskContentProxyService {

    private final TaskRepository taskRepository;
    private final ObjectMapper objectMapper;
    private final TaskContentRemoteRequestResolver remoteRequestResolver;
    private final SsrfProtectedRemoteContentClient remoteContentClient;
    private final TaskFetchRefreshService taskFetchRefreshService;

    public TaskContentProxyService(TaskRepository taskRepository, ObjectMapper objectMapper,
                                   TaskContentRemoteRequestResolver remoteRequestResolver,
                                   SsrfProtectedRemoteContentClient remoteContentClient,
                                   TaskFetchRefreshService taskFetchRefreshService) {
        this.taskRepository = taskRepository;
        this.objectMapper = objectMapper;
        this.remoteRequestResolver = remoteRequestResolver;
        this.remoteContentClient = remoteContentClient;
        this.taskFetchRefreshService = taskFetchRefreshService;
    }

    /** 已验证任务归属后返回 data URI 或经 SSRF 防护的远程视频内容。 */
    public TaskContentPayload loadContent(Integer userId, String taskId) {
        TaskEntity task = loadCompletedUserTask(userId, taskId);
        TaskPrivateData privateData = readPrivateData(task);
        String resultUrl = privateData.getResultUrl();
        if (isTaskProxyContentUrl(task, resultUrl) && remoteRequestResolver.isVertexTask(task)) {
            return loadVertexContent(task);
        }
        if (resultUrl != null && resultUrl.trim().startsWith("data:")) {
            return decodeDataUri(resultUrl.trim());
        }
        return loadRemoteContent(remoteRequestResolver.resolve(task, privateData));
    }

    private TaskContentPayload loadVertexContent(TaskEntity task) {
        // 先复用可恢复的历史响应，避免无必要的 Vertex operation 查询。
        String videoUrl = extractVertexVideoUrl(task.getData());
        if (!videoUrl.isBlank()) {
            return loadVertexResultContent(task, videoUrl);
        }

        // 与 Go VideoProxy 一致，使用提交时密钥重新查询 operation 获取视频字节。
        TaskFetchRefreshResult refreshResult = taskFetchRefreshService.refreshWithResultForPolling(task);
        TaskInfo taskInfo = refreshResult.getTaskInfo();
        if (taskInfo != null && taskInfo.getResultUrl() != null && !taskInfo.getResultUrl().isBlank()) {
            return loadVertexResultContent(task, taskInfo.getResultUrl());
        }
        // 适配器未生成结果地址时，再按 Go 规则直接解析本次上游响应。
        videoUrl = extractVertexVideoUrl(refreshResult.getResponseBody());
        if (!videoUrl.isBlank()) {
            return loadVertexResultContent(task, videoUrl);
        }
        throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex video content is unavailable");
    }

    private TaskContentPayload loadVertexResultContent(TaskEntity task, String resultUrl) {
        String normalizedUrl = resultUrl == null ? "" : resultUrl.trim();
        if (normalizedUrl.startsWith("data:")) {
            return decodeDataUri(normalizedUrl);
        }
        // Vertex 的远程结果同样必须通过既有 SSRF 防护客户端读取。
        TaskPrivateData privateData = new TaskPrivateData();
        privateData.setResultUrl(normalizedUrl);
        return loadRemoteContent(remoteRequestResolver.resolve(task, privateData));
    }

    private String extractVertexVideoUrl(String rawData) {
        if (rawData == null || rawData.isBlank()) {
            return "";
        }
        try {
            return extractVertexVideoUrl(objectMapper.readTree(rawData));
        } catch (Exception exception) {
            // 历史响应无法解析时继续执行上游重查。
            return "";
        }
    }

    private String extractVertexVideoUrl(byte[] rawData) {
        if (rawData == null || rawData.length == 0) {
            return "";
        }
        try {
            return extractVertexVideoUrl(objectMapper.readTree(rawData));
        } catch (Exception exception) {
            // 上游响应解析失败由最终内容不可用错误统一返回。
            return "";
        }
    }

    /** 与 Go 提取顺序一致，兼容 videos、顶层 Base64 及 video 字段。 */
    private String extractVertexVideoUrl(JsonNode root) {
        JsonNode response = root == null ? null : root.path("response");
        if (response == null || !response.isObject()) {
            return "";
        }
        JsonNode firstVideo = response.path("videos").path(0);
        String encodedVideo = firstVideo.path("bytesBase64Encoded").asText("").trim();
        if (!encodedVideo.isEmpty()) {
            return buildVertexDataUri(encodedVideo, firstVideo.path("mimeType").asText(""),
                    firstVideo.path("encoding").asText(""));
        }
        encodedVideo = response.path("bytesBase64Encoded").asText("").trim();
        if (!encodedVideo.isEmpty()) {
            return buildVertexDataUri(encodedVideo, "", response.path("encoding").asText(""));
        }
        String video = response.path("video").asText("").trim();
        if (video.isEmpty()) {
            return "";
        }
        // 部分 Vertex 变体在 video 字段直接返回可访问地址。
        if (video.startsWith("data:") || video.startsWith("http://") || video.startsWith("https://")) {
            return video;
        }
        return buildVertexDataUri(video, "", response.path("encoding").asText(""));
    }

    private String buildVertexDataUri(String encodedVideo, String mimeType, String encoding) {
        String normalizedMimeType = mimeType == null ? "" : mimeType.trim();
        if (normalizedMimeType.isEmpty()) {
            String normalizedEncoding = encoding == null || encoding.isBlank() ? "mp4" : encoding.trim();
            normalizedMimeType = normalizedEncoding.contains("/") ? normalizedEncoding : "video/" + normalizedEncoding;
        }
        return "data:" + normalizedMimeType + ";base64," + encodedVideo;
    }

    private TaskContentPayload loadRemoteContent(TaskContentRemoteRequest remoteRequest) {
        if (remoteRequest == null || remoteRequest.getUrl() == null || remoteRequest.getUrl().isBlank()) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Video URL is empty");
        }
        try {
            RemoteContentResponse response = loadRemoteResponse(remoteRequest);
            if (response.getStatusCode() != 200) {
                response.close();
                throw new BusinessException(ErrorCode.BAD_GATEWAY,
                        "Upstream service returned status " + response.getStatusCode());
            }
            String contentType = response.getContentType();
            return new TaskContentPayload(response.getBody(), response,
                    contentType == null || contentType.isBlank() ? "video/mp4" : contentType);
        } catch (BusinessException exception) {
            throw exception;
        } catch (IllegalArgumentException | IOException exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Failed to fetch video content");
        }
    }

    private RemoteContentResponse loadRemoteResponse(TaskContentRemoteRequest remoteRequest) throws IOException {
        if (remoteRequest.getProxy() == null || remoteRequest.getProxy().isBlank()) {
            return remoteContentClient.get(remoteRequest.getUrl().trim(), remoteRequest.getHeaders());
        }
        return remoteContentClient.get(remoteRequest.getUrl().trim(), remoteRequest.getHeaders(), remoteRequest.getProxy());
    }

    private TaskPrivateData readPrivateData(TaskEntity task) {
        try {
            return task.getPrivateData() == null || task.getPrivateData().isBlank()
                    ? new TaskPrivateData() : objectMapper.readValue(task.getPrivateData(), TaskPrivateData.class);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Task private data is invalid");
        }
    }

    private TaskContentPayload decodeDataUri(String dataUri) {
        int separator = dataUri.indexOf(',');
        if (separator <= 0 || separator == dataUri.length() - 1) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Video data URL is invalid");
        }
        String header = dataUri.substring(0, separator);
        if (!header.startsWith("data:") || !header.contains(";base64")) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Video data URL is unsupported");
        }
        String contentType = header.substring(5, header.indexOf(";base64"));
        String payload = dataUri.substring(separator + 1);
        try {
            // Go 同时兼容标准和 RawStdEncoding。
            byte[] content = decodeBase64(payload);
            return new TaskContentPayload(content, contentType.isBlank() ? "video/mp4" : contentType);
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Video data URL is invalid");
        }
    }

    private byte[] decodeBase64(String payload) {
        try {
            return Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException exception) {
            return Base64.getDecoder().decode(padBase64(payload));
        }
    }

    private String padBase64(String value) {
        int remainder = value.length() % 4;
        return remainder == 0 ? value : value + "=".repeat(4 - remainder);
    }

    private boolean isTaskProxyContentUrl(TaskEntity task, String resultUrl) {
        if (task == null || resultUrl == null || task.getTaskId() == null) {
            return false;
        }
        return resultUrl.contains("/v1/videos/" + task.getTaskId() + "/content");
    }

    private TaskEntity loadCompletedUserTask(Integer userId, String taskId) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        if (taskId == null || taskId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "task_id is required");
        }
        if (!taskRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Task persistence is not available");
        }

        TaskEntity task = taskRepository.findByTaskId(userId, taskId.trim())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Task not found"));
        if (!TaskStatus.SUCCESS.name().equals(task.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_ARGUMENT,
                    "Task is not completed yet, current status: " + task.getStatus()
            );
        }
        return task;
    }
}
