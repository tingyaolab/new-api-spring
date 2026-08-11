package com.tingyao.ai.newapi.domain.channel.upstream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class ChannelUpstreamModelClient {

    private static final Logger log = LoggerFactory.getLogger(ChannelUpstreamModelClient.class);
    private static final Duration UPSTREAM_TIMEOUT = Duration.ofSeconds(30);
    private static final String CLAUDE_VERSION = "2023-06-01";

    /** 订阅型特殊 base_url 需要映射为真实 OpenAI-compatible 地址 */
    private static final Map<String, String> SPECIAL_OPENAI_BASE_URLS = Map.of(
            "glm-coding-plan", "https://open.bigmodel.cn/api/coding/paas/v4",
            "glm-coding-plan-international", "https://api.z.ai/api/coding/paas/v4",
            "kimi-coding-plan", "https://api.kimi.com/coding/v1",
            "doubao-coding-plan", "https://ark.cn-beijing.volces.com/api/coding/v3"
    );

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ChannelKeyCodec channelKeyCodec;
    private final ChannelDefaultBaseUrlResolver channelDefaultBaseUrlResolver;

    public ChannelUpstreamModelClient(HttpClient upstreamHttpClient,
                                       ObjectMapper objectMapper,
                                       ChannelKeyCodec channelKeyCodec,
                                       ChannelDefaultBaseUrlResolver channelDefaultBaseUrlResolver) {
        this.httpClient = upstreamHttpClient;
        this.objectMapper = objectMapper;
        this.channelKeyCodec = channelKeyCodec;
        this.channelDefaultBaseUrlResolver = channelDefaultBaseUrlResolver;
    }

    public List<String> fetchModelIds(ChannelEntity channel) {
        String upstreamUrl = buildPersistedModelsUrl(channel);
        String apiKey = channelKeyCodec.decode(channel).trim();
        Map<String, String> headers = buildHeaders(channel, apiKey);
        return fetchModelIds(channel, upstreamUrl, headers);
    }

    public List<String> fetchModelIdsForProbe(ChannelEntity channel) {
        // 弹窗探测没有持久化渠道上下文，不能复用订阅型 special base URL
        String upstreamUrl = buildProbeModelsUrl(channel);
        String apiKey = channelKeyCodec.decode(channel).trim();
        Map<String, String> headers = buildProbeHeaders(channel, apiKey);
        return fetchModelIds(channel, upstreamUrl, headers);
    }

    private List<String> fetchModelIds(ChannelEntity channel, String upstreamUrl, Map<String, String> headers) {
        HttpRequest request;
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(new URI(upstreamUrl))
                    .timeout(UPSTREAM_TIMEOUT)
                    .header("Accept", "application/json")
                    .GET();
            headers.forEach(builder::header);
            request = builder.build();
        } catch (URISyntaxException exception) {
            throw new IllegalStateException("Invalid upstream models URL: " + upstreamUrl, exception);
        }

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Upstream models request failed, status=" + response.statusCode());
            }
            return parseModelIds(response.body(), channel);
        } catch (IOException exception) {
            log.warn("Fetch upstream models failed, channelId={}, reason={}", channel.getId(), exception.getMessage());
            throw new IllegalStateException("Fetch upstream models failed: " + exception.getMessage(), exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Fetch upstream models interrupted", exception);
        }
    }

    private String buildPersistedModelsUrl(ChannelEntity channel) {
        String baseUrl = resolveBaseUrl(channel);
        Integer type = channel.getType();

        // Ollama 与 Gemini 的模型列表不是 OpenAI data[].id 结构，必须走各自原生端点
        if (Integer.valueOf(4).equals(type)) {
            return baseUrl + "/api/tags";
        }
        if (Integer.valueOf(24).equals(type)) {
            return baseUrl + "/v1beta/models";
        }
        if (Integer.valueOf(17).equals(type)) {
            return baseUrl + "/compatible-mode/v1/models";
        }
        if (Integer.valueOf(26).equals(type)) {
            String specialBaseUrl = SPECIAL_OPENAI_BASE_URLS.get(baseUrl);
            if (specialBaseUrl != null) {
                return specialBaseUrl + "/models";
            }
            return baseUrl + "/api/paas/v4/models";
        }
        if (Integer.valueOf(25).equals(type)) {
            String specialBaseUrl = SPECIAL_OPENAI_BASE_URLS.get(baseUrl);
            if (specialBaseUrl != null) {
                return specialBaseUrl + "/models";
            }
        }
        if (Integer.valueOf(45).equals(type)) {
            String specialBaseUrl = SPECIAL_OPENAI_BASE_URLS.get(baseUrl);
            if (specialBaseUrl != null) {
                return specialBaseUrl + "/v1/models";
            }
        }
        return baseUrl + "/v1/models";
    }

    private String buildProbeModelsUrl(ChannelEntity channel) {
        String baseUrl = resolveBaseUrl(channel);
        Integer type = channel.getType();

        // Go FetchModels 只对弹窗临时探测保留 Ollama/Gemini 特殊端点
        if (Integer.valueOf(4).equals(type)) {
            return baseUrl + "/api/tags";
        }
        if (Integer.valueOf(24).equals(type)) {
            return baseUrl + "/v1beta/models";
        }
        return baseUrl + "/v1/models";
    }

    private List<String> parseModelIds(String responseBody, ChannelEntity channel) {
        try {
            if (Integer.valueOf(4).equals(channel.getType())) {
                return parseOllamaModelIds(responseBody);
            }
            if (Integer.valueOf(24).equals(channel.getType())) {
                return parseGeminiModelIds(responseBody);
            }
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode data = root.get("data");
            if (data == null || !data.isArray()) {
                throw new IllegalStateException("Upstream models response does not contain data array");
            }
            List<String> modelIds = new ArrayList<>();
            for (JsonNode item : data) {
                JsonNode id = item.get("id");
                if (id == null || !id.isTextual()) {
                    continue;
                }
                String modelId = id.asText();
                if (Integer.valueOf(24).equals(channel.getType()) && modelId.startsWith("models/")) {
                    modelId = modelId.substring("models/".length());
                }
                if (!modelId.isBlank()) {
                    modelIds.add(modelId);
                }
            }
            return modelIds;
        } catch (IOException exception) {
            throw new IllegalStateException("Upstream models response is not valid JSON", exception);
        }
    }

    private List<String> parseGeminiModelIds(String responseBody) throws IOException {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode models = root.get("models");
        if (models == null || !models.isArray()) {
            throw new IllegalStateException("Gemini models response does not contain models array");
        }
        List<String> modelIds = new ArrayList<>();
        for (JsonNode item : models) {
            JsonNode name = item.get("name");
            if (name == null || !name.isTextual()) {
                continue;
            }
            String modelName = trimModelsPrefix(name.asText());
            if (!modelName.isBlank()) {
                modelIds.add(modelName);
            }
        }
        return modelIds;
    }

    private List<String> parseOllamaModelIds(String responseBody) throws IOException {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode models = root.get("models");
        if (models == null || !models.isArray()) {
            throw new IllegalStateException("Ollama tags response does not contain models array");
        }
        List<String> modelIds = new ArrayList<>();
        for (JsonNode item : models) {
            JsonNode name = item.get("name");
            if (name != null && name.isTextual() && !name.asText().isBlank()) {
                modelIds.add(name.asText());
            }
        }
        return modelIds;
    }

    private Map<String, String> buildHeaders(ChannelEntity channel, String apiKey) {
        Map<String, String> headers = new HashMap<>();

        // 对齐 Go buildFetchModelsHeaders：Gemini/Claude 不使用 Bearer
        if (Integer.valueOf(24).equals(channel.getType())) {
            headers.put("x-goog-api-key", apiKey);
        } else if (Integer.valueOf(14).equals(channel.getType())) {
            headers.put("x-api-key", apiKey);
            headers.put("anthropic-version", CLAUDE_VERSION);
        } else if (!apiKey.isBlank()) {
            headers.put("Authorization", "Bearer " + apiKey);
        }
        headers.putAll(parseHeaderOverride(channel.getHeaderOverride(), apiKey));
        return headers;
    }

    private Map<String, String> buildProbeHeaders(ChannelEntity channel, String apiKey) {
        if (Integer.valueOf(24).equals(channel.getType())) {
            return Map.of("x-goog-api-key", apiKey);
        }
        if (apiKey.isBlank()) {
            return Map.of();
        }
        return Map.of("Authorization", "Bearer " + apiKey);
    }

    private Map<String, String> parseHeaderOverride(String headerOverride, String apiKey) {
        if (headerOverride == null || headerOverride.isBlank()) {
            return Map.of();
        }
        try {
            JsonNode root = objectMapper.readTree(headerOverride);
            if (root == null || !root.isObject()) {
                return Map.of();
            }
            Map<String, String> headers = new HashMap<>();
            root.fields().forEachRemaining(entry -> {
                String key = entry.getKey() == null ? "" : entry.getKey().trim();
                JsonNode value = entry.getValue();

                // fetch_models 没有下游请求上下文，只能应用静态 header override
                if (isPassthroughRuleKey(key) || value == null || !value.isTextual()) {
                    return;
                }
                headers.put(key, value.asText().replace("{api_key}", apiKey));
            });
            return headers;
        } catch (IOException exception) {
            throw new IllegalStateException("Invalid channel header override JSON", exception);
        }
    }

    private String resolveBaseUrl(ChannelEntity channel) {
        String baseUrl = channelDefaultBaseUrlResolver.resolve(channel.getBaseUrl(), channel.getType());
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl;
    }

    private String trimModelsPrefix(String modelName) {
        if (modelName.startsWith("models/")) {
            return modelName.substring("models/".length());
        }
        return modelName;
    }

    private boolean isPassthroughRuleKey(String key) {
        String trimmedKey = key == null ? "" : key.trim();
        String lowerKey = trimmedKey.toLowerCase();
        return "*".equals(trimmedKey) || lowerKey.startsWith("re:") || lowerKey.startsWith("regex:");
    }

}
