package com.tingyao.ai.newapi.domain.channel.ali.realtime.tts.config;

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

/** 解析 Qwen-TTS-Realtime 渠道配置并选取本次调用的 DashScope Key。 */
@Service
public class QwenRealtimeTtsChannelConfigResolver {

    private final ObjectMapper objectMapper;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;

    public QwenRealtimeTtsChannelConfigResolver(ObjectMapper objectMapper,
                                                 ChannelKeyRuntimeService channelKeyRuntimeService) {
        this.objectMapper = objectMapper;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
    }

    public QwenRealtimeTtsChannelConfig resolve(RealtimeRouteContext routeContext) {
        if (routeContext == null || routeContext.getSelectedChannel() == null
                || !Integer.valueOf(ChannelConstants.TYPE_ALI).equals(routeContext.getSelectedChannel().getType())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime TTS requires an Ali channel");
        }
        JsonNode settings = readSettings(routeContext.getSelectedChannel().getSettings());
        String region = text(settings, "region", "cn-beijing");
        String host = "cn-beijing".equals(region) ? "dashscope.aliyuncs.com" : "dashscope-intl.aliyuncs.com";
        if (!("cn-beijing".equals(region) || "ap-southeast-1".equals(region))) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime TTS region is invalid");
        }
        String endpoint = "wss://" + host + "/api-ws/v1/realtime?model="
                + URLEncoder.encode(routeContext.getUpstreamModel(), StandardCharsets.UTF_8);
        return new QwenRealtimeTtsChannelConfig(endpoint,
                channelKeyRuntimeService.select(routeContext.getSelectedChannel()).getKey(),
                text(settings, "workspace_id", null), text(settings, "voice", "Cherry"));
    }

    private JsonNode readSettings(String settingsJson) {
        try {
            JsonNode root = objectMapper.readTree(settingsJson);
            JsonNode settings = root == null ? null : root.get("qwen_realtime_tts");
            if (settings == null || !settings.isObject() || !settings.path("enabled").asBoolean(false)) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime TTS is not enabled for channel");
            }
            return settings;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Qwen realtime TTS settings are invalid");
        }
    }

    private String text(JsonNode node, String name, String fallback) {
        JsonNode value = node.get(name);
        return value == null || value.isNull() || value.asText().isBlank() ? fallback : value.asText().trim();
    }
}
