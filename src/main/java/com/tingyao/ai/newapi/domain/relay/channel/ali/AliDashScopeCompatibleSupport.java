package com.tingyao.ai.newapi.domain.relay.channel.ali;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.net.http.HttpRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
@Component
public class AliDashScopeCompatibleSupport {

    public static final String DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com";

    private static final String CHAT_COMPLETIONS_PATH = "/compatible-mode/v1/chat/completions";
    private static final String COMPLETIONS_PATH = "/compatible-mode/v1/completions";
    private static final String RESPONSES_PATH = "/api/v2/apps/protocols/compatible-mode/v1/responses";
    private static final String DASH_SCOPE_SSE_HEADER = "X-DashScope-SSE";
    private static final String DASH_SCOPE_PLUGIN_HEADER = "X-DashScope-Plugin";

    public boolean isAliChannel(ChannelEntity channelEntity) {
        return channelEntity != null
                && Integer.valueOf(ChannelConstants.TYPE_ALI).equals(channelEntity.getType());
    }

    public String resolveDefaultBaseUrl(ChannelEntity channelEntity) {
        if (isAliChannel(channelEntity)) {
            return DEFAULT_BASE_URL;
        }
        return null;
    }

    public String buildUpstreamUrl(RelayContext relayContext) {
        String baseUrl = trimTrailingSlash(relayContext.getSelectedChannel().getBaseUrl());
        if (!isAliChannel(relayContext.getSelectedChannel())) {
            if ("/v1/completions".equals(relayContext.getValidatedRequest().getRequestPath())) {
                return baseUrl + "/v1/completions";
            }
            if ("/v1/embeddings".equals(relayContext.getValidatedRequest().getRequestPath())) {
                return baseUrl + "/v1/embeddings";
            }
            if ("/v1/rerank".equals(relayContext.getValidatedRequest().getRequestPath())) {
                return baseUrl + "/v1/rerank";
            }
            if ("/v1/moderations".equals(relayContext.getValidatedRequest().getRequestPath())) {
                return baseUrl + "/v1/moderations";
            }
            if ("/v1/responses".equals(relayContext.getValidatedRequest().getRequestPath())
                    || "/v1/responses/compact".equals(relayContext.getValidatedRequest().getRequestPath())) {
                return baseUrl + relayContext.getValidatedRequest().getRequestPath();
            }
            return baseUrl + "/v1/chat/completions";
        }
        return baseUrl + resolveAliPath(relayContext.getValidatedRequest().getRequestPath());
    }

    public void customizeRequestBody(RelayContext relayContext, ObjectNode objectNode) {
        if (!isAliChannel(relayContext.getSelectedChannel())) {
            return;
        }
        clampTopP(objectNode);
    }

    public void applyHeaders(HttpHeaders headers, RelayContext relayContext) {
        if (!isAliChannel(relayContext.getSelectedChannel())) {
            return;
        }
        if (Boolean.TRUE.equals(relayContext.getValidatedRequest().getRequest().getStream())) {
            headers.set(DASH_SCOPE_SSE_HEADER, "enable");
        }
        applyPluginHeader(headers, relayContext.getSelectedChannel());
    }

    public void applyHeaders(HttpRequest.Builder requestBuilder, RelayContext relayContext) {
        if (!isAliChannel(relayContext.getSelectedChannel())) {
            return;
        }
        if (Boolean.TRUE.equals(relayContext.getValidatedRequest().getRequest().getStream())) {
            requestBuilder.header(DASH_SCOPE_SSE_HEADER, "enable");
        }
        String plugin = normalizePlugin(relayContext.getSelectedChannel());
        if (plugin != null) {
            requestBuilder.header(DASH_SCOPE_PLUGIN_HEADER, plugin);
        }
    }

    private String resolveAliPath(String requestPath) {
        if ("/v1/completions".equals(requestPath)) {
            return COMPLETIONS_PATH;
        }
        if ("/v1/responses".equals(requestPath)) {
            return RESPONSES_PATH;
        }
        return CHAT_COMPLETIONS_PATH;
    }

    private void clampTopP(ObjectNode objectNode) {
        JsonNode topPNode = objectNode.get("top_p");
        if (topPNode == null || !topPNode.isNumber()) {
            return;
        }
        double topP = topPNode.asDouble();
        if (topP >= 1D) {
            objectNode.put("top_p", 0.999D);
            return;
        }
        if (topP <= 0D) {
            objectNode.put("top_p", 0.001D);
        }
    }

    private void applyPluginHeader(HttpHeaders headers, ChannelEntity channelEntity) {
        String plugin = normalizePlugin(channelEntity);
        if (plugin != null) {
            headers.set(DASH_SCOPE_PLUGIN_HEADER, plugin);
        }
    }

    private String normalizePlugin(ChannelEntity channelEntity) {
        String other = channelEntity.getOther();
        if (other == null || other.isBlank()) {
            return null;
        }
        return other.trim();
    }

    private String trimTrailingSlash(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return "";
        }
        String normalizedBaseUrl = baseUrl.trim();
        while (normalizedBaseUrl.endsWith("/")) {
            normalizedBaseUrl = normalizedBaseUrl.substring(0, normalizedBaseUrl.length() - 1);
        }
        return normalizedBaseUrl;
    }
}
