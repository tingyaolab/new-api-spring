package com.tingyao.ai.newapi.domain.channel.test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexOAuthCredential;
import com.tingyao.ai.newapi.domain.channel.test.model.ChannelTestEndpoint;
import com.tingyao.ai.newapi.domain.channel.test.model.ChannelTestPreparedRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 构造 Go channel-test.go 对应的最小上游请求。 */
@Component
public class ChannelTestRequestFactory {

    private static final String DEFAULT_OPENAI_BASE_URL = "https://api.openai.com";
    private static final String DEFAULT_ANTHROPIC_BASE_URL = "https://api.anthropic.com";
    private static final String DEFAULT_GEMINI_BASE_URL = "https://generativelanguage.googleapis.com";
    private static final String DEFAULT_CODEX_BASE_URL = "https://chatgpt.com";
    private static final String COMPACT_MODEL_SUFFIX = "-openai-compact";

    private final ObjectMapper objectMapper;

    public ChannelTestRequestFactory(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ChannelTestPreparedRequest prepare(ChannelEntity channel,
                                              String model,
                                              String endpointType,
                                              boolean stream,
                                              String channelKey) {
        ChannelTestEndpoint pathEndpoint = resolveEndpoint(channel, model, endpointType);
        ChannelTestEndpoint requestEndpoint = resolveRequestEndpoint(model, endpointType);
        boolean explicitEndpoint = endpointType != null && !endpointType.isBlank();
        validateRequestType(pathEndpoint, requestEndpoint);
        if (isChannelType(channel, ChannelConstants.TYPE_ANTHROPIC)) {
            return prepareAnthropic(channel, model, requestEndpoint, explicitEndpoint, stream, channelKey);
        }
        if (isChannelType(channel, ChannelConstants.TYPE_GEMINI)) {
            return prepareGemini(channel, model, requestEndpoint, explicitEndpoint, stream, channelKey);
        }
        if (isChannelType(channel, ChannelConstants.TYPE_CODEX)) {
            return prepareCodex(channel, model, pathEndpoint, stream, channelKey);
        }
        return prepareOpenAiCompatible(
                channel, model, pathEndpoint, requestEndpoint, explicitEndpoint, stream, channelKey);
    }

    private ChannelTestEndpoint resolveEndpoint(ChannelEntity channel, String model, String endpointType) {
        if (endpointType != null && !endpointType.isBlank()) {
            return ChannelTestEndpoint.fromValue(endpointType);
        }
        String normalizedModel = model == null ? "" : model.trim();
        String lowerModel = normalizedModel.toLowerCase();
        if (normalizedModel.endsWith(COMPACT_MODEL_SUFFIX)) {
            return ChannelTestEndpoint.OPENAI_RESPONSE_COMPACT;
        }
        if (isChannelType(channel, ChannelConstants.TYPE_CODEX) || lowerModel.contains("codex")) {
            return ChannelTestEndpoint.OPENAI_RESPONSE;
        }
        if (isChannelType(channel, 45) && lowerModel.contains("seedream")) {
            return ChannelTestEndpoint.IMAGE_GENERATION;
        }
        if (lowerModel.contains("embedding") || lowerModel.startsWith("m3e")
                || lowerModel.contains("bge-") || lowerModel.contains("embed")
                || isChannelType(channel, 44)) {
            return ChannelTestEndpoint.EMBEDDINGS;
        }
        if (lowerModel.contains("rerank")) {
            return ChannelTestEndpoint.JINA_RERANK;
        }
        return ChannelTestEndpoint.OPENAI;
    }

    /** Go 在专用 RelayMode 下会拒绝不匹配的测试 DTO。 */
    private void validateRequestType(ChannelTestEndpoint pathEndpoint,
                                     ChannelTestEndpoint requestEndpoint) {
        boolean typedEndpoint = pathEndpoint == ChannelTestEndpoint.EMBEDDINGS
                || pathEndpoint == ChannelTestEndpoint.IMAGE_GENERATION
                || pathEndpoint == ChannelTestEndpoint.JINA_RERANK
                || pathEndpoint == ChannelTestEndpoint.OPENAI_RESPONSE
                || pathEndpoint == ChannelTestEndpoint.OPENAI_RESPONSE_COMPACT;
        if (typedEndpoint && pathEndpoint != requestEndpoint) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
        }
    }

    /** Go 的路径检测与 buildTestRequest 存在独立优先级，必须分别保留。 */
    private ChannelTestEndpoint resolveRequestEndpoint(String model, String endpointType) {
        if (endpointType != null && !endpointType.isBlank()) {
            return ChannelTestEndpoint.fromValue(endpointType);
        }
        String normalizedModel = model == null ? "" : model.trim();
        String lowerModel = normalizedModel.toLowerCase();
        if (lowerModel.contains("rerank")) {
            return ChannelTestEndpoint.JINA_RERANK;
        }
        if (lowerModel.contains("embedding") || normalizedModel.startsWith("m3e")
                || normalizedModel.contains("bge-")) {
            return ChannelTestEndpoint.EMBEDDINGS;
        }
        if (normalizedModel.endsWith(COMPACT_MODEL_SUFFIX)) {
            return ChannelTestEndpoint.OPENAI_RESPONSE_COMPACT;
        }
        if (lowerModel.contains("codex")) {
            return ChannelTestEndpoint.OPENAI_RESPONSE;
        }
        return ChannelTestEndpoint.OPENAI;
    }

    private ChannelTestPreparedRequest prepareOpenAiCompatible(ChannelEntity channel,
                                                               String model,
                                                               ChannelTestEndpoint pathEndpoint,
                                                               ChannelTestEndpoint requestEndpoint,
                                                               boolean explicitEndpoint,
                                                               boolean stream,
                                                               String channelKey) {
        String body = serialize(buildEndpointBody(model, requestEndpoint, explicitEndpoint, stream));
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + channelKey);
        return prepared(resolveBaseUrl(channel, DEFAULT_OPENAI_BASE_URL) + pathEndpoint.getPath(), body, headers);
    }

    private ChannelTestPreparedRequest prepareAnthropic(ChannelEntity channel,
                                                        String model,
                                                        ChannelTestEndpoint endpoint,
                                                        boolean explicitEndpoint,
                                                        boolean stream,
                                                        String channelKey) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", model);
        body.put("stream", stream);
        body.put("max_tokens", resolveGeneralMaxTokens(model, endpoint, explicitEndpoint));
        addMessage(body.putArray("messages"), "hi");
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("x-api-key", channelKey);
        headers.put("anthropic-version", "2023-06-01");
        return prepared(resolveBaseUrl(channel, DEFAULT_ANTHROPIC_BASE_URL) + "/v1/messages",
                serialize(body), headers);
    }

    private ChannelTestPreparedRequest prepareGemini(ChannelEntity channel,
                                                     String model,
                                                     ChannelTestEndpoint endpoint,
                                                     boolean explicitEndpoint,
                                                     boolean stream,
                                                     String channelKey) {
        if (endpoint == ChannelTestEndpoint.EMBEDDINGS) {
            return prepareGeminiEmbeddings(channel, model, channelKey);
        }
        ObjectNode body = objectMapper.createObjectNode();
        ArrayNode contents = body.putArray("contents");
        ObjectNode content = contents.addObject();
        content.put("role", "user");
        content.putArray("parts").addObject().put("text", "hi");
        int maxOutputTokens = resolveGeneralMaxTokens(model, endpoint, explicitEndpoint);
        body.putObject("generationConfig").put("maxOutputTokens", maxOutputTokens);
        String action = stream ? "streamGenerateContent?alt=sse" : "generateContent";
        Map<String, String> headers = Map.of("x-goog-api-key", channelKey);
        return prepared(resolveBaseUrl(channel, DEFAULT_GEMINI_BASE_URL)
                + "/v1beta/models/" + model + ":" + action, serialize(body), headers);
    }

    /** Gemini 适配器始终将 OpenAI embeddings 测试请求转换为批量原生请求。 */
    private ChannelTestPreparedRequest prepareGeminiEmbeddings(ChannelEntity channel,
                                                                String model,
                                                                String channelKey) {
        ObjectNode body = objectMapper.createObjectNode();
        ObjectNode embeddingRequest = body.putArray("requests").addObject();
        embeddingRequest.put("model", "models/" + model);
        embeddingRequest.putObject("content").putArray("parts").addObject().put("text", "hello world");
        Map<String, String> headers = Map.of("x-goog-api-key", channelKey);
        return prepared(resolveBaseUrl(channel, DEFAULT_GEMINI_BASE_URL)
                + "/v1beta/models/" + model + ":batchEmbedContents", serialize(body), headers);
    }

    private ChannelTestPreparedRequest prepareCodex(ChannelEntity channel,
                                                    String model,
                                                    ChannelTestEndpoint endpoint,
                                                    boolean stream,
                                                    String channelKey) {
        CodexOAuthCredential credential = parseCodexCredential(channelKey);
        ObjectNode body = buildResponsesBody(removeCompactSuffix(model),
                endpoint != ChannelTestEndpoint.OPENAI_RESPONSE_COMPACT && stream);
        if (endpoint == ChannelTestEndpoint.OPENAI_RESPONSE_COMPACT) {
            body.remove("stream");
        }
        body.put("store", false);
        body.put("instructions", "");
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + credential.getAccessToken().trim());
        headers.put("chatgpt-account-id", credential.getAccountId().trim());
        headers.put("OpenAI-Beta", "responses=experimental");
        headers.put("originator", "codex_cli_rs");
        String path = endpoint == ChannelTestEndpoint.OPENAI_RESPONSE_COMPACT
                ? "/backend-api/codex/responses/compact"
                : "/backend-api/codex/responses";
        return prepared(resolveBaseUrl(channel, DEFAULT_CODEX_BASE_URL) + path, serialize(body), headers);
    }

    private ObjectNode buildEndpointBody(String model,
                                         ChannelTestEndpoint endpoint,
                                         boolean explicitEndpoint,
                                         boolean stream) {
        if (endpoint == ChannelTestEndpoint.EMBEDDINGS) {
            ObjectNode body = objectMapper.createObjectNode();
            body.put("model", model);
            body.putArray("input").add("hello world");
            return body;
        }
        if (endpoint == ChannelTestEndpoint.JINA_RERANK) {
            ObjectNode body = objectMapper.createObjectNode();
            body.put("model", model);
            body.put("query", "What is Deep Learning?");
            body.putArray("documents")
                    .add("Deep Learning is a subset of machine learning.")
                    .add("Machine learning is a field of artificial intelligence.");
            body.put("top_n", 2);
            return body;
        }
        if (endpoint == ChannelTestEndpoint.IMAGE_GENERATION) {
            ObjectNode body = objectMapper.createObjectNode();
            body.put("model", model);
            body.put("prompt", "a cute cat");
            body.put("n", 1);
            body.put("size", "1024x1024");
            return body;
        }
        if (endpoint == ChannelTestEndpoint.OPENAI_RESPONSE
                || endpoint == ChannelTestEndpoint.OPENAI_RESPONSE_COMPACT) {
            ObjectNode body = buildResponsesBody(model, stream);
            if (endpoint == ChannelTestEndpoint.OPENAI_RESPONSE_COMPACT) {
                body.remove("stream");
            }
            return body;
        }
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", model);
        body.put("stream", stream);
        if (stream) {
            body.putObject("stream_options").put("include_usage", true);
        }
        addMessage(body.putArray("messages"), "hi");
        body.put("max_tokens", resolveGeneralMaxTokens(model, endpoint, explicitEndpoint));
        return body;
    }

    private int resolveGeneralMaxTokens(String model,
                                        ChannelTestEndpoint requestEndpoint,
                                        boolean explicitEndpoint) {
        if (requestEndpoint == ChannelTestEndpoint.GEMINI) {
            return 3000;
        }
        if (!explicitEndpoint && model != null && model.contains("gemini")) {
            return 3000;
        }
        if (!explicitEndpoint && model != null && model.contains("thinking")
                && !model.contains("claude")) {
            return 50;
        }
        return 16;
    }

    private ObjectNode buildResponsesBody(String model, boolean stream) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", model);
        body.put("stream", stream);
        addMessage(body.putArray("input"), "hi");
        return body;
    }

    private void addMessage(ArrayNode messages, String text) {
        ObjectNode message = messages.addObject();
        message.put("role", "user");
        message.put("content", text);
    }

    private CodexOAuthCredential parseCodexCredential(String channelKey) {
        try {
            CodexOAuthCredential credential = objectMapper.readValue(channelKey, CodexOAuthCredential.class);
            if (credential == null || isBlank(credential.getAccessToken()) || isBlank(credential.getAccountId())) {
                throw new IllegalArgumentException("credential fields are missing");
            }
            return credential;
        } catch (Exception exception) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.CHANNEL_CODEX_CREDENTIAL_INVALID);
        }
    }

    private ChannelTestPreparedRequest prepared(String url, String body, Map<String, String> headers) {
        try {
            return new ChannelTestPreparedRequest(URI.create(url), body, headers);
        } catch (IllegalArgumentException exception) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
        }
    }

    private String serialize(ObjectNode body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (Exception exception) {
            throw new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    private String resolveBaseUrl(ChannelEntity channel, String defaultBaseUrl) {
        String baseUrl = channel == null ? null : channel.getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = defaultBaseUrl;
        }
        return baseUrl.trim().replaceAll("/+$", "");
    }

    private String removeCompactSuffix(String model) {
        return model != null && model.endsWith(COMPACT_MODEL_SUFFIX)
                ? model.substring(0, model.length() - COMPACT_MODEL_SUFFIX.length())
                : model;
    }

    private boolean isChannelType(ChannelEntity channel, int type) {
        return channel != null && Integer.valueOf(type).equals(channel.getType());
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
