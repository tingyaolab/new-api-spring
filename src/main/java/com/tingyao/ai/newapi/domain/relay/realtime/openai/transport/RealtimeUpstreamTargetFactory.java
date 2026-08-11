package com.tingyao.ai.newapi.domain.relay.realtime.openai.transport;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.azure.config.AzureChannelProperties;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.RealtimeUpstreamTarget;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 按 Go OpenAI adaptor 规则构建 Realtime 上游地址与认证信息。 */
@Component
public class RealtimeUpstreamTargetFactory {

    private final ChannelDefaultBaseUrlResolver baseUrlResolver;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;
    private final HeaderOverrideEngine headerOverrideEngine;
    private final AzureChannelProperties azureChannelProperties;

    public RealtimeUpstreamTargetFactory(ChannelDefaultBaseUrlResolver baseUrlResolver,
                                         ChannelKeyRuntimeService channelKeyRuntimeService,
                                         HeaderOverrideEngine headerOverrideEngine,
                                         AzureChannelProperties azureChannelProperties) {
        this.baseUrlResolver = baseUrlResolver;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
        this.headerOverrideEngine = headerOverrideEngine;
        this.azureChannelProperties = azureChannelProperties;
    }

    public RealtimeUpstreamTarget create(RealtimeRouteContext routeContext,
                                         Map<String, String> clientHeaders,
                                         boolean protocolAuthentication) {
        if (routeContext == null || routeContext.getSelectedChannel() == null) {
            throw invalidTarget();
        }
        ChannelEntity channel = routeContext.getSelectedChannel();
        ChannelKeySelection keySelection = channelKeyRuntimeService.select(channel);
        String channelKey = keySelection.getKey();
        URI upstreamUri = buildUri(routeContext, channel);
        Map<String, String> generatedHeaders = buildGeneratedHeaders(channel, channelKey,
                protocolAuthentication);
        Map<String, String> resolvedHeaders = headerOverrideEngine.resolve(
                channel.getHeaderOverride(), generatedHeaders, clientHeaders, channelKey, false);
        List<String> subProtocols = buildSubProtocols(channel, channelKey, protocolAuthentication);
        return new RealtimeUpstreamTarget(upstreamUri, resolvedHeaders, subProtocols);
    }

    private URI buildUri(RealtimeRouteContext routeContext, ChannelEntity channel) {
        String baseUrl = baseUrlResolver.resolve(channel.getBaseUrl(), channel.getType());
        if (baseUrl == null || baseUrl.isBlank()) {
            throw invalidTarget();
        }
        String websocketBaseUrl = toWebSocketUrl(baseUrl.trim());
        String targetUrl;
        if (Integer.valueOf(ChannelConstants.TYPE_AZURE).equals(channel.getType())) {
            targetUrl = trimTrailingSlash(websocketBaseUrl)
                    + "/openai/realtime?deployment=" + encode(routeContext.getUpstreamModel())
                    + "&api-version=" + encode(azureChannelProperties.getDefaultApiVersion());
        } else if (Integer.valueOf(ChannelConstants.TYPE_CUSTOM).equals(channel.getType())) {
            targetUrl = websocketBaseUrl.replace("{model}", encode(routeContext.getUpstreamModel()));
        } else {
            // Go 默认路径保留客户端请求模型；Azure 与 Custom 才显式使用映射后的模型。
            targetUrl = trimTrailingSlash(websocketBaseUrl)
                    + "/v1/realtime?model=" + encode(routeContext.getRequestModel());
        }
        try {
            URI uri = URI.create(targetUrl);
            if (!"ws".equalsIgnoreCase(uri.getScheme()) && !"wss".equalsIgnoreCase(uri.getScheme())) {
                throw invalidTarget();
            }
            return uri;
        } catch (IllegalArgumentException exception) {
            throw invalidTarget();
        }
    }

    private Map<String, String> buildGeneratedHeaders(ChannelEntity channel,
                                                       String channelKey,
                                                       boolean protocolAuthentication) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (Integer.valueOf(ChannelConstants.TYPE_AZURE).equals(channel.getType())) {
            headers.put("api-key", channelKey);
            return headers;
        }
        if (!protocolAuthentication) {
            headers.put("Authorization", "Bearer " + channelKey);
            headers.put("openai-beta", "realtime=v1");
        }
        if (Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(channel.getType())
                && channel.getOpenaiOrganization() != null
                && !channel.getOpenaiOrganization().isBlank()) {
            headers.put("OpenAI-Organization", channel.getOpenaiOrganization().trim());
        }
        return headers;
    }

    private List<String> buildSubProtocols(ChannelEntity channel,
                                            String channelKey,
                                            boolean protocolAuthentication) {
        if (!protocolAuthentication || Integer.valueOf(ChannelConstants.TYPE_AZURE).equals(channel.getType())) {
            return List.of();
        }
        List<String> protocols = new ArrayList<>();
        protocols.add("realtime");
        protocols.add("openai-insecure-api-key." + channelKey);
        protocols.add("openai-beta.realtime-v1");
        return protocols;
    }

    private String toWebSocketUrl(String baseUrl) {
        if (baseUrl.regionMatches(true, 0, "https://", 0, 8)) {
            return "wss://" + baseUrl.substring(8);
        }
        if (baseUrl.regionMatches(true, 0, "http://", 0, 7)) {
            return "ws://" + baseUrl.substring(7);
        }
        return baseUrl;
    }

    private String trimTrailingSlash(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }
        return value.substring(0, end);
    }

    private String encode(String value) {
        String safeValue = value == null ? "" : value;
        return URLEncoder.encode(safeValue, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private I18nBusinessException invalidTarget() {
        return new I18nBusinessException(ErrorCode.BAD_GATEWAY,
                I18nMessageKeys.CHANNEL_NO_VALID_UPSTREAM);
    }
}
