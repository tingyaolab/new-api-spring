package com.tingyao.ai.newapi.domain.relay.channel.anthropic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayNonStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicSettingsResolver;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

/** 原生 Anthropic Messages 非流式请求的渠道适配器。 */
@Service
public class AnthropicNativeAdapter implements RelayNonStreamUpstreamClient, RelayStreamUpstreamClient {

    private static final String DEFAULT_ANTHROPIC_VERSION = "2023-06-01";
    // 仅回传诊断和缓存相关头，避免将上游内部头暴露给调用方。
    private static final Set<String> RESPONSE_HEADER_ALLOWLIST = Set.of(
            HttpHeaders.CONTENT_TYPE.toLowerCase(Locale.ROOT),
            HttpHeaders.CACHE_CONTROL.toLowerCase(Locale.ROOT),
            HttpHeaders.RETRY_AFTER.toLowerCase(Locale.ROOT),
            "x-request-id",
            "request-id"
    );

    private final WebClient.Builder webClientBuilder;
    private final HttpClient upstreamHttpClient;
    private final ObjectMapper objectMapper;
    private final ChannelKeyCodec channelKeyCodec;
    private final ParamOverrideEngine paramOverrideEngine;
    private final HeaderOverrideEngine headerOverrideEngine;
    private final AnthropicSettingsResolver anthropicSettingsResolver;

    public AnthropicNativeAdapter(WebClient.Builder webClientBuilder,
                                  HttpClient upstreamHttpClient,
                                  ObjectMapper objectMapper,
                                  ChannelKeyCodec channelKeyCodec,
                                  ParamOverrideEngine paramOverrideEngine,
                                  HeaderOverrideEngine headerOverrideEngine,
                                  AnthropicSettingsResolver anthropicSettingsResolver) {
        this.webClientBuilder = webClientBuilder;
        this.upstreamHttpClient = upstreamHttpClient;
        this.objectMapper = objectMapper;
        this.channelKeyCodec = channelKeyCodec;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
        this.anthropicSettingsResolver = anthropicSettingsResolver;
    }

    @Override
    public RelayHttpResponse invoke(RelayContext relayContext) {
        validateAnthropicChannel(relayContext);
        String channelKey = resolveChannelKey(relayContext);
        RelayOverrideResult overrideResult = prepareUpstreamRequest(relayContext);
        ObjectNode upstreamBody = extractRequestBody(overrideResult);
        Map<String, String> overrideHeaders = resolveOverrideHeaders(relayContext, overrideResult, channelKey);
        String serializedBody = serializeBody(upstreamBody);

        // 选路、计费和重试已由编排器统一处理，此处只负责协议级上游调用。
        return webClientBuilder.build()
                .post()
                .uri(buildUpstreamUrl(relayContext))
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .headers(headers -> applyRequestHeaders(headers, relayContext, channelKey, overrideHeaders))
                .bodyValue(serializedBody)
                .exchangeToMono(response -> response.bodyToMono(String.class)
                        .defaultIfEmpty("")
                        .map(body -> new RelayHttpResponse(
                                response.statusCode(),
                                filterResponseHeaders(response.headers().asHttpHeaders()),
                                body,
                                resolveUpstreamRequestId(response.headers().asHttpHeaders())
                        )))
                .onErrorMap(exception -> new BusinessException(
                        ErrorCode.BAD_GATEWAY, "Anthropic upstream request failed"))
                .blockOptional()
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR,
                "Anthropic upstream response is empty"));
    }

    @Override
    public RelayStreamUpstreamResponse openStream(RelayContext relayContext) {
        validateAnthropicChannel(relayContext);
        String channelKey = resolveChannelKey(relayContext);
        RelayOverrideResult overrideResult = prepareUpstreamRequest(relayContext);
        ObjectNode upstreamBody = extractRequestBody(overrideResult);
        Map<String, String> overrideHeaders = resolveOverrideHeaders(relayContext, overrideResult, channelKey);
        String serializedBody = serializeBody(upstreamBody);

        try {
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(buildUpstreamUrl(relayContext)))
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString(serializedBody));
            applyStreamRequestHeaders(requestBuilder, relayContext, channelKey, overrideHeaders);

            HttpResponse<InputStream> upstreamResponse = upstreamHttpClient.send(
                    requestBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());
            HttpHeaders upstreamHeaders = toSpringHeaders(upstreamResponse);
            String upstreamRequestId = resolveUpstreamRequestId(upstreamHeaders);
            if (!isSuccessfulStatus(upstreamResponse.statusCode())) {
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            org.springframework.http.HttpStatusCode.valueOf(upstreamResponse.statusCode()),
                            filterResponseHeaders(upstreamHeaders),
                            new String(bodyStream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8),
                            "Anthropic upstream returned non-2xx response before stream started",
                            upstreamRequestId
                    );
                }
            }
            if (!isEventStreamResponse(upstreamHeaders)) {
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            org.springframework.http.HttpStatusCode.valueOf(upstreamResponse.statusCode()),
                            filterResponseHeaders(upstreamHeaders),
                            new String(bodyStream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8),
                            "Anthropic upstream returned non-sse content-type for stream request",
                            upstreamRequestId
                    );
                }
            }
            return RelayStreamUpstreamResponse.stream(
                    org.springframework.http.HttpStatusCode.valueOf(upstreamResponse.statusCode()),
                    buildStreamResponseHeaders(upstreamHeaders),
                    upstreamResponse.body(),
                    upstreamRequestId
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Anthropic upstream stream request failed");
        }
    }

    private void validateAnthropicChannel(RelayContext relayContext) {
        if (relayContext == null || relayContext.getSelectedChannel() == null
                || !Integer.valueOf(ChannelConstants.TYPE_ANTHROPIC)
                .equals(relayContext.getSelectedChannel().getType())) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED,
                    "Anthropic Messages only supports Anthropic channels");
        }
    }

    private String resolveChannelKey(RelayContext relayContext) {
        if (relayContext.getUsingKey() != null && !relayContext.getUsingKey().isBlank()) {
            return relayContext.getUsingKey();
        }
        return channelKeyCodec.decode(relayContext.getSelectedChannel());
    }

    private RelayOverrideResult prepareUpstreamRequest(RelayContext relayContext) {
        JsonNode rootNode = relayContext.getValidatedRequest().getRootNode();
        if (!(rootNode instanceof ObjectNode objectNode)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Anthropic request body is invalid");
        }
        ObjectNode requestBody = objectNode.deepCopy();
        requestBody.put("model", relayContext.getUpstreamModel());
        applyDefaultMaxTokens(requestBody, relayContext.getUpstreamModel());
        return paramOverrideEngine.apply(relayContext, requestBody);
    }

    /** 默认输出长度必须在模型映射后按上游模型查找，与 Go ClaudeHelper 保持一致。 */
    private void applyDefaultMaxTokens(ObjectNode requestBody, String upstreamModel) {
        JsonNode maxTokensNode = requestBody.get("max_tokens");
        if (maxTokensNode == null || maxTokensNode.isNull() || maxTokensNode.asInt() == 0) {
            requestBody.put("max_tokens", anthropicSettingsResolver.resolveDefaultMaxTokens(upstreamModel));
        }
    }

    private ObjectNode extractRequestBody(RelayOverrideResult overrideResult) {
        if (!(overrideResult.getRequestBody() instanceof ObjectNode overriddenBody)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Anthropic request body is invalid");
        }
        return overriddenBody;
    }

    private Map<String, String> resolveOverrideHeaders(RelayContext relayContext,
                                                       RelayOverrideResult overrideResult,
                                                       String channelKey) {
        return headerOverrideEngine.resolve(
                relayContext.getSelectedChannel().getHeaderOverride(),
                overrideResult.getRuntimeHeaders(),
                relayContext.getValidatedRequest().getRequestHeaders(),
                channelKey,
                false,
                overrideResult.isRuntimeHeadersFinal()
        );
    }

    private String serializeBody(ObjectNode upstreamBody) {
        try {
            return objectMapper.writeValueAsString(upstreamBody);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to serialize Anthropic request");
        }
    }

    private String buildUpstreamUrl(RelayContext relayContext) {
        String baseUrl = relayContext.getSelectedChannel().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Anthropic channel base URL is unavailable");
        }
        String normalizedBaseUrl = baseUrl.trim().replaceAll("/+$", "");
        // ChannelBaseUrl 按 Go 约定不包含资源路径，避免渠道尾随斜杠导致双斜杠。
        return normalizedBaseUrl + "/v1/messages";
    }

    private void applyRequestHeaders(HttpHeaders headers,
                                     RelayContext relayContext,
                                     String channelKey,
                                     Map<String, String> overrideHeaders) {
        headers.set("x-api-key", channelKey);
        headers.set("anthropic-version", resolveRequestHeader(
                relayContext.getValidatedRequest().getRequestHeaders(), "anthropic-version", DEFAULT_ANTHROPIC_VERSION));
        copyOptionalHeader(headers, relayContext.getValidatedRequest().getRequestHeaders(), "anthropic-beta");
        anthropicSettingsResolver.appendModelHeaders(relayContext.getRequestModel(), headers);
        if (overrideHeaders != null) {
            overrideHeaders.forEach(headers::set);
        }
    }

    private void applyStreamRequestHeaders(HttpRequest.Builder requestBuilder,
                                           RelayContext relayContext,
                                           String channelKey,
                                           Map<String, String> overrideHeaders) {
        requestBuilder.setHeader("x-api-key", channelKey);
        requestBuilder.setHeader("anthropic-version", resolveRequestHeader(
                relayContext.getValidatedRequest().getRequestHeaders(), "anthropic-version", DEFAULT_ANTHROPIC_VERSION));
        String anthropicBeta = findRequestHeader(relayContext.getValidatedRequest().getRequestHeaders(), "anthropic-beta");
        if (anthropicBeta != null && !anthropicBeta.isBlank()) {
            requestBuilder.setHeader("anthropic-beta", anthropicBeta.trim());
        }
        HttpHeaders modelHeaders = new HttpHeaders();
        anthropicSettingsResolver.appendModelHeaders(relayContext.getRequestModel(), modelHeaders);
        modelHeaders.forEach((name, values) -> values.forEach(value -> requestBuilder.setHeader(name, value)));
        headerOverrideEngine.apply(requestBuilder, overrideHeaders);
    }

    private String resolveRequestHeader(Map<String, String> requestHeaders, String name, String defaultValue) {
        String value = findRequestHeader(requestHeaders, name);
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private void copyOptionalHeader(HttpHeaders targetHeaders, Map<String, String> sourceHeaders, String headerName) {
        String value = findRequestHeader(sourceHeaders, headerName);
        if (value != null && !value.isBlank()) {
            targetHeaders.set(headerName, value.trim());
        }
    }

    private String findRequestHeader(Map<String, String> requestHeaders, String headerName) {
        if (requestHeaders == null) {
            return null;
        }
        for (Map.Entry<String, String> header : requestHeaders.entrySet()) {
            if (headerName.equalsIgnoreCase(header.getKey())) {
                return header.getValue();
            }
        }
        return null;
    }

    private HttpHeaders filterResponseHeaders(HttpHeaders upstreamHeaders) {
        HttpHeaders responseHeaders = new HttpHeaders();
        upstreamHeaders.forEach((name, values) -> {
            if (!RESPONSE_HEADER_ALLOWLIST.contains(name.toLowerCase(Locale.ROOT))) {
                return;
            }
            values.forEach(value -> responseHeaders.add(name, value));
        });
        return responseHeaders;
    }

    private HttpHeaders buildStreamResponseHeaders(HttpHeaders upstreamHeaders) {
        HttpHeaders responseHeaders = filterResponseHeaders(upstreamHeaders);
        responseHeaders.setContentType(MediaType.TEXT_EVENT_STREAM);
        responseHeaders.setCacheControl("no-cache");
        responseHeaders.set("X-Accel-Buffering", "no");
        return responseHeaders;
    }

    private HttpHeaders toSpringHeaders(HttpResponse<?> upstreamResponse) {
        HttpHeaders headers = new HttpHeaders();
        upstreamResponse.headers().map().forEach((name, values) -> values.forEach(value -> headers.add(name, value)));
        return headers;
    }

    private boolean isEventStreamResponse(HttpHeaders headers) {
        MediaType contentType = headers.getContentType();
        return contentType != null && contentType.isCompatibleWith(MediaType.TEXT_EVENT_STREAM);
    }

    private boolean isSuccessfulStatus(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }

    private String resolveUpstreamRequestId(HttpHeaders headers) {
        String requestId = headers.getFirst("request-id");
        if (requestId == null || requestId.isBlank()) {
            requestId = headers.getFirst("x-request-id");
        }
        return requestId == null || requestId.isBlank() ? null : requestId.trim();
    }
}
