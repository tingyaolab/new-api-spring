package com.tingyao.ai.newapi.domain.task.adapter.vertex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ChannelUpstreamException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiChannelSettings;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiSettingsResolver;
import com.tingyao.ai.newapi.domain.task.adapter.gemini.GeminiVeoTaskAdapter;
import com.tingyao.ai.newapi.domain.task.adapter.OpenAiVideoConverterSupport;
import com.tingyao.ai.newapi.domain.task.model.TaskFetchRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.model.TaskUpstreamContext;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
/** Vertex Veo 异步任务查询与视频结果解析。 */
@Component
public class VertexVeoTaskAdapter implements TaskAdapter {

    private static final String DEFAULT_API_VERSION = "v1";
    private static final Pattern REGION_PATTERN = Pattern.compile("locations/([a-z0-9-]+)/");
    private static final Pattern PROJECT_PATTERN = Pattern.compile("projects/([^/]+)/locations/");
    private static final Pattern MODEL_PATTERN = Pattern.compile("models/([^/]+)/operations/");

    private final ObjectMapper objectMapper;
    private final VertexAiAccessTokenService vertexAiAccessTokenService;
    private final GeminiVeoTaskAdapter geminiVeoTaskAdapter;
    private final VertexAiSettingsResolver vertexAiSettingsResolver;
    private final HttpClient httpClient;

    @Autowired
    public VertexVeoTaskAdapter(ObjectMapper objectMapper,
                                 VertexAiAccessTokenService vertexAiAccessTokenService,
                                 GeminiVeoTaskAdapter geminiVeoTaskAdapter,
                                 VertexAiSettingsResolver vertexAiSettingsResolver) {
        this(objectMapper, vertexAiAccessTokenService, geminiVeoTaskAdapter, vertexAiSettingsResolver,
                HttpClient.newBuilder().build());
    }

    VertexVeoTaskAdapter(ObjectMapper objectMapper, VertexAiAccessTokenService vertexAiAccessTokenService,
                          GeminiVeoTaskAdapter geminiVeoTaskAdapter,
                          VertexAiSettingsResolver vertexAiSettingsResolver,
                          HttpClient httpClient) {
        this.objectMapper = objectMapper;
        this.vertexAiAccessTokenService = vertexAiAccessTokenService;
        this.geminiVeoTaskAdapter = geminiVeoTaskAdapter;
        this.vertexAiSettingsResolver = vertexAiSettingsResolver;
        this.httpClient = httpClient;
    }

    @Override
    public String platform() {
        return String.valueOf(ChannelConstants.TYPE_VERTEX_AI);
    }

    @Override
    public void validateRequestAndSetAction(TaskSubmitRequest request) {
        geminiVeoTaskAdapter.validateRequestAndSetAction(request);
    }

    @Override
    public Map<String, Double> estimateBilling(TaskSubmitRequest request) {
        return geminiVeoTaskAdapter.estimateBilling(request);
    }

    @Override
    public TaskSubmitResult submit(TaskSubmitRequest request, TaskUpstreamContext upstreamContext) {
        validateSubmitContext(upstreamContext);
        VertexAiServiceAccountToken token = vertexAiAccessTokenService.getAccessToken(
                upstreamContext.getChannel().getId(), upstreamContext.getApiKey());
        byte[] requestBody = writeSubmitBody(request);
        HttpRequest upstreamRequest = HttpRequest.newBuilder()
                .uri(URI.create(buildSubmitUrl(upstreamContext, token)))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.getAccessToken())
                .header("x-goog-user-project", token.getCredentials().getProjectId())
                .POST(HttpRequest.BodyPublishers.ofByteArray(requestBody))
                .build();
        HttpResponse<byte[]> response = execute(upstreamRequest);
        if (response.statusCode() != 200) {
            throw new ChannelUpstreamException(response.statusCode(), "bad_response_status_code", false,
                    "Vertex Veo upstream returned an invalid response");
        }
        TaskSubmitResult result = new TaskSubmitResult();
        result.setPlatform(platform());
        result.setUpstreamTaskId(encodeOperationName(readOperationName(response.body())));
        result.setTaskData(response.body());
        return result;
    }

    @Override
    public byte[] fetchTask(TaskFetchRequest request) {
        String upstreamOperationName = decodeOperationName(request);
        VertexAiServiceAccountToken token = vertexAiAccessTokenService.getAccessToken(null, request.getKey());
        byte[] body = writeFetchBody(upstreamOperationName);
        HttpRequest upstreamRequest = HttpRequest.newBuilder()
                .uri(URI.create(buildFetchUrl(request.getBaseUrl(), upstreamOperationName)))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.getAccessToken())
                .header("x-goog-user-project", token.getCredentials().getProjectId())
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
        HttpResponse<byte[]> response = execute(upstreamRequest);
        if (response.statusCode() != 200) {
            throw new ChannelUpstreamException(response.statusCode(), "bad_response_status_code", false,
                    "Vertex Veo task query returned an invalid response");
        }
        return response.body();
    }

    @Override
    public TaskInfo parseTaskResult(byte[] responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            if (root == null || !root.isObject()) {
                throw new IOException("response is not an object");
            }
            TaskInfo taskInfo = new TaskInfo();
            String errorMessage = root.path("error").path("message").asText("").trim();
            if (!errorMessage.isEmpty()) {
                taskInfo.setStatus(TaskStatus.FAILURE);
                taskInfo.setProgress("100%");
                taskInfo.setFailReason(errorMessage);
            } else if (!root.path("done").asBoolean(false)) {
                taskInfo.setStatus(TaskStatus.IN_PROGRESS);
                taskInfo.setProgress("50%");
            } else {
                taskInfo.setStatus(TaskStatus.SUCCESS);
                taskInfo.setProgress("100%");
                String videoDataUrl = resolveVideoDataUrl(root.path("response"));
                if (!videoDataUrl.isEmpty()) {
                    taskInfo.setResultUrl(videoDataUrl);
                }
            }
            taskInfo.setRawData(responseBody);
            return taskInfo;
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex Veo task response is invalid");
        }
    }

    @Override
    public byte[] convertToOpenAiVideo(TaskEntity task) {
        try {
            Map<String, ?> metadata = resolveMetadata(task);
            long completedAt = task.getUpdatedAt() == null ? 0L : task.getUpdatedAt();
            return OpenAiVideoConverterSupport.writeVideo(objectMapper, task, completedAt, metadata);
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex Veo task data is invalid");
        }
    }

    String buildFetchUrl(String baseUrl, String operationName) {
        String projectId = matchedValue(PROJECT_PATTERN, operationName);
        String modelName = matchedValue(MODEL_PATTERN, operationName);
        if (projectId.isEmpty() || modelName.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex Veo operation name is invalid");
        }
        String region = matchedValue(REGION_PATTERN, operationName);
        String normalizedRegion = region.isEmpty() ? "us-central1" : region;
        String apiBaseUrl = resolveApiBaseUrl(baseUrl, projectId, normalizedRegion);
        return apiBaseUrl + "/publishers/google/models/" + modelName + ":fetchPredictOperation";
    }

    String buildSubmitUrl(TaskUpstreamContext upstreamContext, VertexAiServiceAccountToken token) {
        VertexAiChannelSettings settings = vertexAiSettingsResolver.resolve(
                upstreamContext.getChannel(), upstreamContext.getUpstreamModelName());
        if (settings.isApiKeyMode()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Vertex Veo task submission requires service account credentials");
        }
        String apiBaseUrl = resolveApiBaseUrl(upstreamContext.getBaseUrl(), token.getCredentials().getProjectId(),
                settings.getRegion());
        return apiBaseUrl + "/publishers/google/models/" + upstreamContext.getUpstreamModelName().trim()
                + ":predictLongRunning";
    }

    private void validateSubmitContext(TaskUpstreamContext upstreamContext) {
        if (upstreamContext == null || upstreamContext.getChannel() == null
                || upstreamContext.getChannel().getId() == null
                || upstreamContext.getApiKey() == null || upstreamContext.getApiKey().isBlank()
                || upstreamContext.getUpstreamModelName() == null || upstreamContext.getUpstreamModelName().isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Vertex Veo upstream context is incomplete");
        }
    }

    private byte[] writeSubmitBody(TaskSubmitRequest request) {
        try {
            // Vertex Veo 与 Gemini Veo 使用同一套 instances / parameters 请求结构。
            return objectMapper.writeValueAsBytes(geminiVeoTaskAdapter.buildVeoRequestPayload(request));
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex Veo request cannot be serialized");
        }
    }

    private String readOperationName(byte[] responseBody) {
        try {
            String operationName = objectMapper.readTree(responseBody).path("name").asText("").trim();
            if (operationName.isEmpty()) {
                throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex Veo upstream operation name is missing");
            }
            return operationName;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex Veo upstream response is invalid");
        }
    }

    private String encodeOperationName(String operationName) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(operationName.getBytes(StandardCharsets.UTF_8));
    }

    private String decodeOperationName(TaskFetchRequest request) {
        if (request == null || request.getKey() == null || request.getKey().isBlank()
                || request.getBody() == null || !(request.getBody().get("task_id") instanceof String taskId)
                || taskId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex Veo task query is incomplete");
        }
        try {
            return new String(Base64.getUrlDecoder().decode(taskId), StandardCharsets.UTF_8).trim();
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vertex Veo upstream task ID is invalid");
        }
    }

    private byte[] writeFetchBody(String operationName) {
        try {
            return objectMapper.writeValueAsBytes(java.util.Map.of("operationName", operationName));
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Vertex Veo task query cannot be serialized");
        }
    }

    private HttpResponse<byte[]> execute(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ChannelUpstreamException(null, "upstream_request_interrupted", false,
                    "Vertex Veo task query was interrupted", exception);
        } catch (IOException exception) {
            throw new ChannelUpstreamException(null, "upstream_request_failed", false,
                    "Vertex Veo task query failed", exception);
        }
    }

    private String resolveVideoDataUrl(JsonNode response) {
        JsonNode firstVideo = response.path("videos").path(0);
        String encodedVideo = firstVideo.path("bytesBase64Encoded").asText("").trim();
        if (!encodedVideo.isEmpty()) {
            return toDataUrl(encodedVideo, firstVideo.path("mimeType").asText(""), firstVideo.path("encoding").asText(""));
        }
        encodedVideo = response.path("bytesBase64Encoded").asText("").trim();
        if (!encodedVideo.isEmpty()) {
            return toDataUrl(encodedVideo, "", response.path("encoding").asText(""));
        }
        encodedVideo = response.path("video").asText("").trim();
        return encodedVideo.isEmpty() ? "" : toDataUrl(encodedVideo, "", response.path("encoding").asText(""));
    }

    private String toDataUrl(String encodedVideo, String mimeType, String encoding) {
        String normalizedMimeType = mimeType == null ? "" : mimeType.trim();
        if (normalizedMimeType.isEmpty()) {
            String normalizedEncoding = encoding == null || encoding.isBlank() ? "mp4" : encoding.trim();
            normalizedMimeType = normalizedEncoding.contains("/") ? normalizedEncoding : "video/" + normalizedEncoding;
        }
        return "data:" + normalizedMimeType + ";base64," + encodedVideo;
    }

    private String resolveApiBaseUrl(String baseUrl, String projectId, String region) {
        String normalizedBaseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        if (!normalizedBaseUrl.isEmpty()) {
            String versionedUrl = normalizedBaseUrl.endsWith("/" + DEFAULT_API_VERSION)
                    ? normalizedBaseUrl : normalizedBaseUrl + "/" + DEFAULT_API_VERSION;
            return versionedUrl + "/projects/" + projectId + "/locations/" + region;
        }
        if ("global".equals(region)) {
            return "https://aiplatform.googleapis.com/" + DEFAULT_API_VERSION
                    + "/projects/" + projectId + "/locations/global";
        }
        return "https://" + region + "-aiplatform.googleapis.com/" + DEFAULT_API_VERSION
                + "/projects/" + projectId + "/locations/" + region;
    }

    private String matchedValue(Pattern pattern, String value) {
        Matcher matcher = pattern.matcher(value);
        return matcher.find() ? matcher.group(1) : "";
    }

    private Map<String, ?> resolveMetadata(TaskEntity task) {
        String resultUrl = readResultUrl(task);
        if (resultUrl.startsWith("data:")) {
            return Map.of("url", resultUrl);
        }
        return Map.of();
    }

    private String readResultUrl(TaskEntity task) {
        if (task == null || task.getPrivateData() == null || task.getPrivateData().isBlank()) {
            return "";
        }
        try {
            return objectMapper.readTree(task.getPrivateData()).path("result_url").asText("").trim();
        } catch (Exception exception) {
            return "";
        }
    }
}
