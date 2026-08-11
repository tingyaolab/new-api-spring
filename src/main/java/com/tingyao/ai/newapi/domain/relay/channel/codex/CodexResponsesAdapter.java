package com.tingyao.ai.newapi.domain.relay.channel.codex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexOAuthCredential;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

/** 调用 ChatGPT Subscription（Codex）Responses 上游。 */
@Service
public class CodexResponsesAdapter {

    private static final String DEFAULT_BASE_URL = "https://chatgpt.com";
    private static final String RESPONSES_PATH = "/backend-api/codex/responses";
    private static final String RESPONSES_COMPACT_PATH = "/backend-api/codex/responses/compact";

    private final ObjectMapper objectMapper;
    private final ChannelKeyCodec channelKeyCodec;
    private final ParamOverrideEngine paramOverrideEngine;
    private final HeaderOverrideEngine headerOverrideEngine;
    private final HttpClient httpClient;

    public CodexResponsesAdapter(ObjectMapper objectMapper, ChannelKeyCodec channelKeyCodec,
                                 ParamOverrideEngine paramOverrideEngine, HeaderOverrideEngine headerOverrideEngine) {
        this.objectMapper = objectMapper;
        this.channelKeyCodec = channelKeyCodec;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
        this.httpClient = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    public RelayHttpResponse invoke(RelayContext relayContext, JsonNode requestBody) {
        PreparedRequest preparedRequest = prepare(relayContext, requestBody, false);
        try {
            HttpResponse<String> response = httpClient.send(buildRequest(preparedRequest, false), HttpResponse.BodyHandlers.ofString());
            HttpHeaders headers = toHeaders(response);
            return new RelayHttpResponse(HttpStatusCode.valueOf(response.statusCode()), headers, response.body(),
                    resolveRequestId(headers));
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Codex upstream request failed");
        }
    }

    /** Compact 端点固定非流式，且不注入普通 Responses 的 store 参数。 */
    public RelayHttpResponse invokeCompact(RelayContext relayContext, JsonNode requestBody) {
        PreparedRequest preparedRequest = prepare(relayContext, requestBody, true);
        try {
            HttpResponse<String> response = httpClient.send(buildRequest(preparedRequest, false), HttpResponse.BodyHandlers.ofString());
            HttpHeaders headers = toHeaders(response);
            return new RelayHttpResponse(HttpStatusCode.valueOf(response.statusCode()), headers, response.body(),
                    resolveRequestId(headers));
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Codex compact upstream request failed");
        }
    }

    public RelayStreamUpstreamResponse openStream(RelayContext relayContext, JsonNode requestBody) {
        PreparedRequest preparedRequest = prepare(relayContext, requestBody, false);
        try {
            HttpResponse<InputStream> response = httpClient.send(buildRequest(preparedRequest, true), HttpResponse.BodyHandlers.ofInputStream());
            HttpStatusCode statusCode = HttpStatusCode.valueOf(response.statusCode());
            HttpHeaders headers = toHeaders(response);
            String requestId = resolveRequestId(headers);
            if (!statusCode.is2xxSuccessful() || !isEventStream(headers)) {
                try (InputStream body = response.body()) {
                    return RelayStreamUpstreamResponse.buffered(statusCode, headers,
                            new String(body.readAllBytes(), StandardCharsets.UTF_8),
                            "codex upstream did not establish an event stream", requestId);
                }
            }
            return RelayStreamUpstreamResponse.stream(statusCode, headers, response.body(), requestId);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Codex upstream stream request failed");
        }
    }

    private PreparedRequest prepare(RelayContext relayContext, JsonNode requestBody, boolean compact) {
        try {
            CodexOAuthCredential credential = parseCredential(resolveChannelKey(relayContext));
            ObjectNode body = requestBody instanceof ObjectNode objectNode ? objectNode.deepCopy() : objectMapper.createObjectNode();
            body.put("model", resolveUpstreamModel(relayContext));
            if (!compact) {
                body.put("store", false);
                body.remove("max_output_tokens");
                body.remove("temperature");
            }
            if (!body.has("instructions") || body.path("instructions").isNull()) {
                body.put("instructions", "");
            }
            RelayOverrideResult overrideResult = paramOverrideEngine.apply(relayContext, body);
            Map<String, String> headers = headerOverrideEngine.resolve(relayContext.getSelectedChannel().getHeaderOverride(),
                    overrideResult.getRuntimeHeaders(), relayContext.getValidatedRequest().getRequestHeaders(), "", false,
                    overrideResult.isRuntimeHeadersFinal());
            return new PreparedRequest(objectMapper.writeValueAsString(overrideResult.getRequestBody()), credential, headers,
                    resolveUrl(relayContext, compact));
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.CHANNEL_CODEX_CREDENTIAL_INVALID);
        }
    }

    private HttpRequest buildRequest(PreparedRequest preparedRequest, boolean stream) {
        HttpRequest.Builder builder = HttpRequest.newBuilder().uri(URI.create(preparedRequest.url))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + preparedRequest.credential.getAccessToken().trim())
                .header("chatgpt-account-id", preparedRequest.credential.getAccountId().trim())
                .header("OpenAI-Beta", "responses=experimental")
                .header("originator", "codex_cli_rs")
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, stream ? MediaType.TEXT_EVENT_STREAM_VALUE : MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(preparedRequest.body));
        headerOverrideEngine.apply(builder, preparedRequest.headers);
        return builder.build();
    }

    private CodexOAuthCredential parseCredential(String channelKey) throws Exception {
        CodexOAuthCredential credential = objectMapper.readValue(channelKey, CodexOAuthCredential.class);
        if (credential == null || isBlank(credential.getAccessToken()) || isBlank(credential.getAccountId())) {
            throw new IllegalArgumentException("Codex credential is invalid");
        }
        return credential;
    }

    private String resolveChannelKey(RelayContext relayContext) {
        if (relayContext.getUsingKey() != null && !relayContext.getUsingKey().isBlank()) {
            return relayContext.getUsingKey();
        }
        return channelKeyCodec.decode(relayContext.getSelectedChannel());
    }

    private String resolveUrl(RelayContext relayContext, boolean compact) {
        String baseUrl = relayContext.getSelectedChannel().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = DEFAULT_BASE_URL;
        }
        return baseUrl.replaceAll("/+$", "") + (compact ? RESPONSES_COMPACT_PATH : RESPONSES_PATH);
    }

    private String resolveUpstreamModel(RelayContext relayContext) {
        String model = relayContext.getUpstreamModel();
        return model != null && model.endsWith("-openai-compact")
                ? model.substring(0, model.length() - "-openai-compact".length())
                : model;
    }

    private HttpHeaders toHeaders(HttpResponse<?> response) {
        HttpHeaders headers = new HttpHeaders();
        response.headers().map().forEach((name, values) -> values.forEach(value -> headers.add(name, value)));
        return headers;
    }

    private boolean isEventStream(HttpHeaders headers) {
        String contentType = headers.getFirst(HttpHeaders.CONTENT_TYPE);
        try {
            return contentType != null && MediaType.parseMediaType(contentType).isCompatibleWith(MediaType.TEXT_EVENT_STREAM);
        } catch (InvalidMediaTypeException exception) {
            return false;
        }
    }

    private String resolveRequestId(HttpHeaders headers) {
        String requestId = headers.getFirst("x-request-id");
        return isBlank(requestId) ? null : requestId.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static class PreparedRequest {
        private final String body;
        private final CodexOAuthCredential credential;
        private final Map<String, String> headers;
        private final String url;

        private PreparedRequest(String body, CodexOAuthCredential credential, Map<String, String> headers, String url) {
            this.body = body;
            this.credential = credential;
            this.headers = headers;
            this.url = url;
        }
    }
}
