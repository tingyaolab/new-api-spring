package com.tingyao.ai.newapi.domain.relay.channel.gemini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiChannelSettings;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiSettingsResolver;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiUrlBuilder;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiSettingsResolver;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Service
public class GeminiNativeAdapter {

    private static final Set<String> RESPONSE_HEADER_ALLOWLIST = Set.of(
            HttpHeaders.CONTENT_TYPE.toLowerCase(Locale.ROOT),
            HttpHeaders.CACHE_CONTROL.toLowerCase(Locale.ROOT),
            HttpHeaders.RETRY_AFTER.toLowerCase(Locale.ROOT),
            "x-request-id",
            "request-id",
            "x-goog-request-id"
    );
    private static final String GEMINI_API_KEY_HEADER = "x-goog-api-key";

    private final WebClient.Builder webClientBuilder;
    private final HttpClient upstreamHttpClient;
    private final ChannelKeyCodec channelKeyCodec;
    private final VertexAiAccessTokenService vertexAiAccessTokenService;
    private final VertexAiSettingsResolver vertexAiSettingsResolver;
    private final VertexAiUrlBuilder vertexAiUrlBuilder;
    private final ObjectMapper objectMapper;
    private final ParamOverrideEngine paramOverrideEngine;
    private final HeaderOverrideEngine headerOverrideEngine;
    private final GeminiSettingsResolver geminiSettingsResolver;

    public GeminiNativeAdapter(WebClient.Builder webClientBuilder,
                               ChannelKeyCodec channelKeyCodec,
                               VertexAiAccessTokenService vertexAiAccessTokenService,
                               VertexAiSettingsResolver vertexAiSettingsResolver,
                               VertexAiUrlBuilder vertexAiUrlBuilder,
                               ObjectMapper objectMapper,
                               ParamOverrideEngine paramOverrideEngine,
                               HeaderOverrideEngine headerOverrideEngine,
                               GeminiSettingsResolver geminiSettingsResolver) {
        this.webClientBuilder = webClientBuilder;
        this.upstreamHttpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        this.channelKeyCodec = channelKeyCodec;
        this.vertexAiAccessTokenService = vertexAiAccessTokenService;
        this.vertexAiSettingsResolver = vertexAiSettingsResolver;
        this.vertexAiUrlBuilder = vertexAiUrlBuilder;
        this.objectMapper = objectMapper;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
        this.geminiSettingsResolver = geminiSettingsResolver;
    }

    public RelayHttpResponse invokeGenerateContent(RelayContext relayContext) {
        return invokeGenerateContent(relayContext, relayContext.getValidatedRequest().getRootNode());
    }

    /** 供协议转换入口发送已转换的 Gemini 请求体。 */
    public RelayHttpResponse invokeGenerateContent(RelayContext relayContext, JsonNode requestBody) {
        String channelKey = resolveChannelKey(relayContext);
        PreparedGeminiRequest preparedRequest = prepareRequest(relayContext, channelKey, requestBody);
        UpstreamRequestTarget target = buildGenerateContentTarget(relayContext, false, channelKey);
        return executeJsonRequest(preparedRequest, target);
    }

    /** 供 OpenAI Embeddings 协议入口调用 Gemini 批量嵌入端点。 */
    public RelayHttpResponse invokeBatchEmbedContents(RelayContext relayContext, JsonNode requestBody) {
        String channelKey = resolveChannelKey(relayContext);
        PreparedGeminiRequest preparedRequest = prepareRequest(relayContext, channelKey, requestBody);
        UpstreamRequestTarget target = buildBatchEmbedContentsTarget(relayContext, channelKey);
        return executeJsonRequest(preparedRequest, target);
    }

    private RelayHttpResponse executeJsonRequest(PreparedGeminiRequest preparedRequest, UpstreamRequestTarget target) {
        WebClient.RequestHeadersSpec<?> requestSpec = webClientBuilder.build()
                .post()
                .uri(target.getUrl())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .bodyValue(preparedRequest.getBody());
        requestSpec = applyTargetHeaders(requestSpec, target);
        requestSpec = requestSpec.headers(headers -> headerOverrideEngine.apply(headers, preparedRequest.getHeaders()));

        return requestSpec
                .exchangeToMono(clientResponse -> clientResponse.bodyToMono(String.class)
                        .defaultIfEmpty("")
                        .map(body -> new RelayHttpResponse(
                                clientResponse.statusCode(),
                                filterRelayResponseHeaders(clientResponse.headers().asHttpHeaders()),
                                body,
                                resolveUpstreamRequestId(clientResponse.headers().asHttpHeaders())
                        )))
                .onErrorMap(WebClientResponseException.class,
                        exception -> new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini upstream returned an invalid response"))
                .onErrorMap(exception -> !(exception instanceof BusinessException),
                        exception -> new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini upstream request failed"))
                .blockOptional()
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "Gemini upstream response is empty"));
    }

    public RelayStreamUpstreamResponse openGenerateContentStream(RelayContext relayContext) {
        return openGenerateContentStream(relayContext, relayContext.getValidatedRequest().getRootNode());
    }

    /** 供协议转换入口使用已转换的 Gemini 请求体建立 SSE 连接。 */
    public RelayStreamUpstreamResponse openGenerateContentStream(RelayContext relayContext, JsonNode requestBody) {
        String channelKey = resolveChannelKey(relayContext);
        PreparedGeminiRequest preparedRequest = prepareRequest(
                relayContext, channelKey, requestBody);

        try {
            UpstreamRequestTarget target = buildGenerateContentTarget(relayContext, true, channelKey);
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(target.getUrl()))
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString(preparedRequest.getBody()));
            applyTargetHeaders(requestBuilder, target);
            headerOverrideEngine.apply(requestBuilder, preparedRequest.getHeaders());
            HttpRequest request = requestBuilder.build();
            HttpResponse<InputStream> upstreamResponse = upstreamHttpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofInputStream()
            );
            HttpStatusCode statusCode = HttpStatusCode.valueOf(upstreamResponse.statusCode());
            HttpHeaders upstreamHeaders = toSpringHeaders(upstreamResponse);
            HttpHeaders responseHeaders = filterRelayResponseHeaders(upstreamHeaders);
            String upstreamRequestId = resolveUpstreamRequestId(upstreamHeaders);
            if (!isSuccess(statusCode.value())) {
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            statusCode,
                            responseHeaders,
                            readResponseBody(bodyStream),
                            "gemini upstream returned non-2xx response before stream started",
                            upstreamRequestId
                    );
                }
            }
            if (!isEventStreamResponse(responseHeaders)) {
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            statusCode,
                            responseHeaders,
                            readResponseBody(bodyStream),
                            buildUnexpectedContentTypeReason(responseHeaders),
                            upstreamRequestId
                    );
                }
            }
            return RelayStreamUpstreamResponse.stream(statusCode, responseHeaders, upstreamResponse.body(), upstreamRequestId);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini upstream stream request failed");
        }
    }

    private UpstreamRequestTarget buildGenerateContentTarget(RelayContext relayContext, boolean stream, String channelKey) {
        if (isVertexChannel(relayContext)) {
            return buildVertexAiGenerateContentTarget(relayContext, stream, channelKey);
        }
        String baseUrl = relayContext.getSelectedChannel().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Gemini channel base URL is not configured");
        }
        String action = stream ? "streamGenerateContent?alt=sse" : "generateContent";
        UpstreamRequestTarget target = new UpstreamRequestTarget(
                trimTrailingSlash(baseUrl) + "/" + geminiSettingsResolver.resolveApiVersion(relayContext.getUpstreamModel())
                        + "/models/" + relayContext.getUpstreamModel() + ":" + action
        );
        target.addHeader(GEMINI_API_KEY_HEADER, channelKey);
        return target;
    }

    private UpstreamRequestTarget buildBatchEmbedContentsTarget(RelayContext relayContext, String channelKey) {
        if (isVertexChannel(relayContext)) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED, "Vertex AI embeddings are not supported yet");
        }
        String baseUrl = relayContext.getSelectedChannel().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Gemini channel base URL is not configured");
        }
        String url = trimTrailingSlash(baseUrl) + "/"
                + geminiSettingsResolver.resolveApiVersion(relayContext.getUpstreamModel())
                + "/models/" + relayContext.getUpstreamModel() + ":batchEmbedContents";
        UpstreamRequestTarget target = new UpstreamRequestTarget(url);
        target.addHeader(GEMINI_API_KEY_HEADER, channelKey);
        return target;
    }

    private String resolveChannelKey(RelayContext relayContext) {
        if (relayContext.getUsingKey() != null && !relayContext.getUsingKey().isBlank()) {
            return relayContext.getUsingKey();
        }
        return channelKeyCodec.decode(relayContext.getSelectedChannel());
    }

    private PreparedGeminiRequest prepareRequest(RelayContext relayContext, String channelKey, JsonNode requestBody) {
        try {
            RelayOverrideResult overrideResult = paramOverrideEngine.apply(
                    relayContext,
                    requestBody
            );
            Map<String, String> headers = headerOverrideEngine.resolve(
                    relayContext.getSelectedChannel().getHeaderOverride(),
                    overrideResult.getRuntimeHeaders(),
                    relayContext.getValidatedRequest().getRequestHeaders(),
                    channelKey,
                    false,
                    overrideResult.isRuntimeHeadersFinal()
            );
            return new PreparedGeminiRequest(objectMapper.writeValueAsString(overrideResult.getRequestBody()), headers);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to build Gemini upstream body");
        }
    }

    private UpstreamRequestTarget buildVertexAiGenerateContentTarget(RelayContext relayContext, boolean stream, String channelKey) {
        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(
                relayContext.getSelectedChannel(),
                relayContext.getUpstreamModel()
        );
        if (channelSettings.isApiKeyMode()) {
            return new UpstreamRequestTarget(vertexAiUrlBuilder.buildGeminiGenerateContentUrl(
                    relayContext.getSelectedChannel(),
                    relayContext.getUpstreamModel(),
                    stream,
                    channelKey
            ));
        }

        VertexAiServiceAccountToken token = vertexAiAccessTokenService.getAccessToken(
                relayContext.getSelectedChannel().getId(),
                channelKey
        );
        UpstreamRequestTarget target = new UpstreamRequestTarget(vertexAiUrlBuilder.buildGeminiGenerateContentUrlWithServiceAccount(
                relayContext.getSelectedChannel(),
                relayContext.getUpstreamModel(),
                stream,
                token.getCredentials().getProjectId()
        ));
        target.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token.getAccessToken());
        target.addHeader("x-goog-user-project", token.getCredentials().getProjectId());
        return target;
    }

    private boolean isVertexChannel(RelayContext relayContext) {
        return vertexAiSettingsResolver.isVertexChannel(relayContext.getSelectedChannel());
    }

    private String trimTrailingSlash(String value) {
        String trimmedValue = value.trim();
        while (trimmedValue.endsWith("/")) {
            trimmedValue = trimmedValue.substring(0, trimmedValue.length() - 1);
        }
        return trimmedValue;
    }

    private WebClient.RequestHeadersSpec<?> applyTargetHeaders(WebClient.RequestHeadersSpec<?> requestSpec,
                                                               UpstreamRequestTarget target) {
        WebClient.RequestHeadersSpec<?> currentRequestSpec = requestSpec;
        for (HeaderValue headerValue : target.getHeaders()) {
            currentRequestSpec = currentRequestSpec.header(headerValue.getName(), headerValue.getValue());
        }
        return currentRequestSpec;
    }

    private void applyTargetHeaders(HttpRequest.Builder requestBuilder, UpstreamRequestTarget target) {
        for (HeaderValue headerValue : target.getHeaders()) {
            requestBuilder.header(headerValue.getName(), headerValue.getValue());
        }
    }

    private HttpHeaders filterRelayResponseHeaders(HttpHeaders upstreamHeaders) {
        HttpHeaders relayHeaders = new HttpHeaders();
        upstreamHeaders.forEach((headerName, headerValues) -> {
            if (!shouldPassthroughResponseHeader(headerName)) {
                return;
            }
            for (String headerValue : headerValues) {
                relayHeaders.add(headerName, headerValue);
            }
        });
        return relayHeaders;
    }

    private HttpHeaders toSpringHeaders(HttpResponse<?> response) {
        HttpHeaders httpHeaders = new HttpHeaders();
        response.headers().map().forEach((headerName, headerValues) -> headerValues.forEach(headerValue -> httpHeaders.add(headerName, headerValue)));
        return httpHeaders;
    }

    private boolean isSuccess(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }

    private String readResponseBody(InputStream bodyStream) throws IOException {
        if (bodyStream == null) {
            return "";
        }
        return new String(bodyStream.readAllBytes(), StandardCharsets.UTF_8);
    }

    private boolean isEventStreamResponse(HttpHeaders headers) {
        String contentType = headers.getFirst(HttpHeaders.CONTENT_TYPE);
        if (contentType == null || contentType.isBlank()) {
            return false;
        }
        try {
            return MediaType.parseMediaType(contentType).isCompatibleWith(MediaType.TEXT_EVENT_STREAM);
        } catch (InvalidMediaTypeException exception) {
            return false;
        }
    }

    private String buildUnexpectedContentTypeReason(HttpHeaders headers) {
        String contentType = headers.getFirst(HttpHeaders.CONTENT_TYPE);
        if (contentType == null || contentType.isBlank()) {
            return "gemini upstream returned 2xx response without content-type for stream request";
        }
        return "gemini upstream returned non-sse content-type for stream request: " + contentType;
    }

    private boolean shouldPassthroughResponseHeader(String headerName) {
        String normalizedHeaderName = headerName.toLowerCase(Locale.ROOT);
        if (RESPONSE_HEADER_ALLOWLIST.contains(normalizedHeaderName)) {
            return true;
        }
        return hasHeaderPrefix(normalizedHeaderName, List.of("x-ratelimit-", "ratelimit-"));
    }

    private boolean hasHeaderPrefix(String headerName, List<String> prefixes) {
        for (String prefix : prefixes) {
            if (headerName.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private String resolveUpstreamRequestId(HttpHeaders headers) {
        String requestId = headers.getFirst("x-goog-request-id");
        if (requestId == null || requestId.isBlank()) {
            requestId = headers.getFirst("x-request-id");
        }
        if (requestId == null || requestId.isBlank()) {
            return null;
        }
        return requestId.trim();
    }

    private static class UpstreamRequestTarget {

        private final String url;
        private final List<HeaderValue> headers = new java.util.ArrayList<>();

        private UpstreamRequestTarget(String url) {
            this.url = url;
        }

        public String getUrl() {
            return url;
        }

        public List<HeaderValue> getHeaders() {
            return headers;
        }

        public void addHeader(String name, String value) {
            headers.add(new HeaderValue(name, value));
        }
    }

    private static class HeaderValue {

        private final String name;
        private final String value;

        private HeaderValue(String name, String value) {
            this.name = name;
            this.value = value;
        }

        public String getName() {
            return name;
        }

        public String getValue() {
            return value;
        }
    }

    private static class PreparedGeminiRequest {

        private final String body;
        private final Map<String, String> headers;

        private PreparedGeminiRequest(String body, Map<String, String> headers) {
            this.body = body;
            this.headers = headers;
        }

        public String getBody() {
            return body;
        }

        public Map<String, String> getHeaders() {
            return headers;
        }
    }
}
