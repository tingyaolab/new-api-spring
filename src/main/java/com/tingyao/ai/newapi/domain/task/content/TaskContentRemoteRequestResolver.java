package com.tingyao.ai.newapi.domain.task.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 按 Go VideoProxy 的渠道规则确定视频 URL 与认证头。 */
@Service
public class TaskContentRemoteRequestResolver {

    private static final String DEFAULT_OPENAI_BASE_URL = "https://api.openai.com";

    private final ChannelRepository channelRepository;
    private final ChannelKeyCodec channelKeyCodec;
    private final ObjectMapper objectMapper;

    public TaskContentRemoteRequestResolver(ChannelRepository channelRepository, ChannelKeyCodec channelKeyCodec,
                                            ObjectMapper objectMapper) {
        this.channelRepository = channelRepository;
        this.channelKeyCodec = channelKeyCodec;
        this.objectMapper = objectMapper;
    }

    public TaskContentRemoteRequest resolve(TaskEntity task, TaskPrivateData privateData) {
        if (task == null || privateData == null) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Task content source is invalid");
        }
        ChannelEntity channel = loadChannel(task);
        if (channel.getType() == ChannelConstants.TYPE_OPENAI || channel.getType() == ChannelConstants.TYPE_SORA) {
            return resolveOpenAiVideoRequest(task, privateData, channel);
        }
        if (channel.getType() == ChannelConstants.TYPE_GEMINI) {
            return resolveGeminiVideoRequest(task, channel);
        }
        if (channel.getType() == ChannelConstants.TYPE_VERTEX_AI && isTaskProxyContentUrl(privateData.getResultUrl(), task)) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED,
                    "Vertex video content resolution is not implemented");
        }
        return new TaskContentRemoteRequest(privateData.getResultUrl(), Map.of(), resolveChannelProxy(channel));
    }

    /** 内容代理按任务所属渠道判断，不依赖可能过期的平台字段。 */
    public boolean isVertexTask(TaskEntity task) {
        return loadChannel(task).getType() == ChannelConstants.TYPE_VERTEX_AI;
    }

    private ChannelEntity loadChannel(TaskEntity task) {
        if (task.getChannelId() == null || !channelRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Task channel is not available");
        }
        return channelRepository.findById(task.getChannelId())
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "Task channel is not available"));
    }

    private TaskContentRemoteRequest resolveOpenAiVideoRequest(TaskEntity task, TaskPrivateData privateData,
                                                                ChannelEntity channel) {
        String upstreamTaskId = privateData.resolveUpstreamTaskId(task.getTaskId());
        if (upstreamTaskId == null || upstreamTaskId.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Upstream video task ID is missing");
        }
        String baseUrl = normalizeBaseUrl(channel.getBaseUrl());
        String authorization = "Bearer " + channelKeyCodec.decode(channel);
        // OpenAI/Sora 内容端点由渠道地址派生，不能使用任务里可能过期的结果 URL。
        return new TaskContentRemoteRequest(baseUrl + "/v1/videos/" + upstreamTaskId.trim() + "/content",
                Map.of("Authorization", authorization), resolveChannelProxy(channel));
    }

    private TaskContentRemoteRequest resolveGeminiVideoRequest(TaskEntity task, ChannelEntity channel) {
        String videoUrl = extractGeminiVideoUrl(task.getData());
        if (videoUrl.isBlank()) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED,
                    "Gemini video content URL is unavailable");
        }
        return new TaskContentRemoteRequest(appendApiKey(videoUrl, channelKeyCodec.decode(channel)), Map.of(),
                resolveChannelProxy(channel));
    }

    private String extractGeminiVideoUrl(String taskData) {
        if (taskData == null || taskData.isBlank()) {
            return "";
        }
        try {
            JsonNode root = objectMapper.readTree(taskData);
            return root.at("/response/generateVideoResponse/generatedVideos/0/video/uri").asText("").trim();
        } catch (Exception exception) {
            return "";
        }
    }

    private String appendApiKey(String videoUrl, String apiKey) {
        if (apiKey == null || apiKey.isBlank() || videoUrl.contains("key=")) {
            return videoUrl;
        }
        return videoUrl + (videoUrl.contains("?") ? "&key=" : "?key=") + apiKey;
    }

    private String normalizeBaseUrl(String baseUrl) {
        String value = baseUrl == null || baseUrl.isBlank() ? DEFAULT_OPENAI_BASE_URL : baseUrl.trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    /** 渠道 setting 的无效代理配置按 Go 语义降级为直连。 */
    private String resolveChannelProxy(ChannelEntity channel) {
        if (channel == null || channel.getSetting() == null || channel.getSetting().isBlank()) {
            return "";
        }
        try {
            return objectMapper.readTree(channel.getSetting()).path("proxy").asText("").trim();
        } catch (Exception exception) {
            return "";
        }
    }

    private boolean isTaskProxyContentUrl(String url, TaskEntity task) {
        return url != null && task.getTaskId() != null
                && url.contains("/v1/videos/" + task.getTaskId() + "/content");
    }
}
