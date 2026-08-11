package com.tingyao.ai.newapi.domain.channel.ali.realtime.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;

/** 解析 Qwen-ASR 实时渠道配置并选取本次调用的 DashScope Key。 */
@Service
public class QwenRealtimeAsrChannelConfigResolver {

    private final ObjectMapper objectMapper;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;

    public QwenRealtimeAsrChannelConfigResolver(ObjectMapper objectMapper,
                                                 ChannelKeyRuntimeService channelKeyRuntimeService) {
        this.objectMapper = objectMapper;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
    }

    public QwenRealtimeAsrChannelConfig resolve(RealtimeRouteContext routeContext, String language) {
        if (routeContext == null || routeContext.getSelectedChannel() == null
                || !Integer.valueOf(ChannelConstants.TYPE_ALI).equals(routeContext.getSelectedChannel().getType())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime ASR requires an Ali channel");
        }
        JsonNode settings = readSettings(routeContext.getSelectedChannel().getSettings());
        String workspaceId = requiredText(settings, "workspace_id");
        String region = text(settings, "region", "cn-beijing");
        if (!("cn-beijing".equals(region) || "ap-southeast-1".equals(region))) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime ASR region is invalid");
        }
        String endpoint = "wss://" + workspaceId + "." + region
                + ".maas.aliyuncs.com/api-ws/v1/realtime?model="
                + URLEncoder.encode(routeContext.getUpstreamModel(), StandardCharsets.UTF_8);
        String apiKey = channelKeyRuntimeService.select(routeContext.getSelectedChannel()).getKey();
        return new QwenRealtimeAsrChannelConfig(endpoint, apiKey, routeContext.getUpstreamModel(), language);
    }

    private JsonNode readSettings(String settingsJson) {
        try {
            JsonNode root = objectMapper.readTree(settingsJson);
            JsonNode settings = root == null ? null : root.get("qwen_realtime_asr");
            if (settings == null || !settings.isObject() || !settings.path("enabled").asBoolean(false)) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime ASR is not enabled for channel");
            }
            return settings;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime ASR settings are invalid");
        }
    }

    private String requiredText(JsonNode node, String name) {
        String value = text(node, name, null);
        if (value == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime ASR " + name + " is required");
        }
        return value;
    }

    private String text(JsonNode node, String name, String fallback) {
        JsonNode value = node.get(name);
        return value == null || value.isNull() || value.asText().isBlank() ? fallback : value.asText().trim();
    }
}
