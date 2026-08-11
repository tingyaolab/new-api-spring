package com.tingyao.ai.newapi.domain.relay.channel.vertex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiChannelSettings;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiRequestMode;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiSettingsResolver;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiUrlBuilder;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayNonStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

/** Vertex AI OpenSource 非流式 OpenAI-compatible 上游适配器。 */
@Service
public class VertexOpenSourceAdapter implements RelayNonStreamUpstreamClient, RelayStreamUpstreamClient {

    // 仅保留对客户端诊断、节流和上游追踪有意义的响应头。
    private static final Set<String> RESPONSE_HEADER_ALLOWLIST = Set.of(
            HttpHeaders.CONTENT_TYPE.toLowerCase(Locale.ROOT),
            HttpHeaders.CACHE_CONTROL.toLowerCase(Locale.ROOT),
            HttpHeaders.RETRY_AFTER.toLowerCase(Locale.ROOT),
            "x-request-id",
            "request-id",
            "x-goog-request-id"
    );

    private final WebClient.Builder webClientBuilder;
    private final HttpClient upstreamHttpClient;
    private final ObjectMapper objectMapper;
    private final ChannelKeyCodec channelKeyCodec;
    private final VertexAiAccessTokenService vertexAiAccessTokenService;
    private final VertexAiSettingsResolver vertexAiSettingsResolver;
    private final VertexAiUrlBuilder vertexAiUrlBuilder;
    private final ParamOverrideEngine paramOverrideEngine;
    private final HeaderOverrideEngine headerOverrideEngine;

    public VertexOpenSourceAdapter(WebClient.Builder webClientBuilder,
                                   HttpClient upstreamHttpClient,
                                   ObjectMapper objectMapper,
                                   ChannelKeyCodec channelKeyCodec,
                                   VertexAiAccessTokenService vertexAiAccessTokenService,
                                   VertexAiSettingsResolver vertexAiSettingsResolver,
                                   VertexAiUrlBuilder vertexAiUrlBuilder,
                                   ParamOverrideEngine paramOverrideEngine,
                                   HeaderOverrideEngine headerOverrideEngine) {
        this.webClientBuilder = webClientBuilder;
        this.upstreamHttpClient = upstreamHttpClient;
        this.objectMapper = objectMapper;
        this.channelKeyCodec = channelKeyCodec;
        this.vertexAiAccessTokenService = vertexAiAccessTokenService;
        this.vertexAiSettingsResolver = vertexAiSettingsResolver;
        this.vertexAiUrlBuilder = vertexAiUrlBuilder;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
    }

    @Override
    public RelayHttpResponse invoke(RelayContext relayContext) {
        return invoke(relayContext, relayContext.getValidatedRequest().getRootNode());
    }

    /** 允许 OpenAI 协议转换链传入已完成转换的请求体。 */
    public RelayHttpResponse invoke(RelayContext relayContext, JsonNode requestBody) {
        validateVertexOpenSourceChannel(relayContext);
        String channelKey = resolveChannelKey(relayContext);
        RelayOverrideResult overrideResult = prepareUpstreamRequest(relayContext, requestBody);
        Map<String, String> overrideHeaders = resolveOverrideHeaders(relayContext, overrideResult, channelKey);
        HttpHeaders authenticationHeaders = new HttpHeaders();
        String upstreamUrl = buildUpstreamUrl(relayContext, channelKey, authenticationHeaders);
        String serializedBody = serializeBody(overrideResult);

        return webClientBuilder.build()
                .post()
                .uri(upstreamUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .headers(headers -> applyRequestHeaders(headers, authenticationHeaders, overrideHeaders))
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
                        ErrorCode.BAD_GATEWAY, "Vertex AI OpenSource upstream request failed"))
                .blockOptional()
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR,
                        "Vertex AI OpenSource upstream response is empty"));
    }

    @Override
    public RelayStreamUpstreamResponse openStream(RelayContext relayContext) {
        return openStream(relayContext, relayContext.getValidatedRequest().getRootNode());
    }

    /** 允许协议转换链复用 OpenAI-compatible 的 Vertex SSE 连接。 */
    public RelayStreamUpstreamResponse openStream(RelayContext relayContext, JsonNode requestBody) {
        validateVertexOpenSourceChannel(relayContext);
        String channelKey = resolveChannelKey(relayContext);
        RelayOverrideResult overrideResult = prepareUpstreamRequest(relayContext, requestBody);
        Map<String, String> overrideHeaders = resolveOverrideHeaders(relayContext, overrideResult, channelKey);
        HttpHeaders authenticationHeaders = new HttpHeaders();
        String upstreamUrl = buildUpstreamUrl(relayContext, channelKey, authenticationHeaders);
        String serializedBody = serializeBody(overrideResult);

        try {
            // OpenSource 流式与非流式共用同一 OpenAI-compatible URL。
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(upstreamUrl))
                    .POST(HttpRequest.BodyPublishers.ofString(serializedBody));
            applyStreamRequestHeaders(requestBuilder, authenticationHeaders, overrideHeaders);
            HttpResponse<InputStream> upstreamResponse = upstreamHttpClient.send(
                    requestBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());
            HttpHeaders upstreamHeaders = toSpringHeaders(upstreamResponse);
            org.springframework.http.HttpStatusCode statusCode = org.springframework.http.HttpStatusCode.valueOf(
                    upstreamResponse.statusCode());
            String upstreamRequestId = resolveUpstreamRequestId(upstreamHeaders);
            if (!isSuccessfulStatus(statusCode.value())) {
                // 非成功响应通常是 JSON 错误体，必须先缓冲以触发现有退款和治理。
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            statusCode,
                            filterResponseHeaders(upstreamHeaders),
                            readResponseBody(bodyStream),
                            "Vertex AI OpenSource upstream returned non-2xx response before stream started",
                            upstreamRequestId
                    );
                }
            }
            if (!isEventStreamResponse(upstreamHeaders)) {
                // 2xx 非 SSE 不能交给 OpenAI 流式 usage 解析器。
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            statusCode,
                            filterResponseHeaders(upstreamHeaders),
                            readResponseBody(bodyStream),
                            "Vertex AI OpenSource upstream returned non-sse content-type for stream request",
                            upstreamRequestId
                    );
                }
            }
            // Go 直接调用 OpenAI 流处理器，Spring 主链据此原样转发 chunk。
            return RelayStreamUpstreamResponse.stream(
                    statusCode,
                    buildStreamResponseHeaders(upstreamHeaders),
                    upstreamResponse.body(),
                    upstreamRequestId
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex AI OpenSource upstream stream request failed");
        }
    }

    private void validateVertexOpenSourceChannel(RelayContext relayContext) {
        if (relayContext == null || relayContext.getSelectedChannel() == null
                || !vertexAiSettingsResolver.isVertexChannel(relayContext.getSelectedChannel())) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED,
                    "Vertex AI OpenSource adapter requires a Vertex AI channel");
        }
        // Vertex 同一渠道按上游模型分派，只有 Llama 或 -maas 进入本适配器。
        if (vertexAiSettingsResolver.resolveRequestMode(relayContext.getUpstreamModel())
                != VertexAiRequestMode.OPEN_SOURCE) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED,
                    "Vertex AI OpenSource adapter requires an OpenSource model");
        }
    }

    private String resolveChannelKey(RelayContext relayContext) {
        // 重试时沿用已选密钥，确保服务账号 token 的缓存键稳定。
        if (relayContext.getUsingKey() != null && !relayContext.getUsingKey().isBlank()) {
            return relayContext.getUsingKey();
        }
        return channelKeyCodec.decode(relayContext.getSelectedChannel());
    }

    private RelayOverrideResult prepareUpstreamRequest(RelayContext relayContext, JsonNode requestBody) {
        if (!(requestBody instanceof ObjectNode objectNode)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "OpenAI request body is invalid");
        }
        ObjectNode upstreamRequest = objectNode.deepCopy();
        if ("/pg/chat/completions".equals(relayContext.getValidatedRequest().getRequestPath())) {
            // Playground group 仅参与本地选路，不能传给 OpenAI-compatible 上游。
            upstreamRequest.remove("group");
        }
        // Go OpenSource 分支保持 OpenAI 结构，只替换模型映射结果。
        upstreamRequest.put("model", relayContext.getUpstreamModel());
        return paramOverrideEngine.apply(relayContext, upstreamRequest);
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

    private String buildUpstreamUrl(RelayContext relayContext,
                                    String channelKey,
                                    HttpHeaders authenticationHeaders) {
        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(
                relayContext.getSelectedChannel(), relayContext.getUpstreamModel());
        if (channelSettings.isApiKeyMode()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Vertex AI OpenSource mode does not support API key authentication");
        }

        // OpenSource 的项目路径和计费头都必须来自服务账号凭据。
        VertexAiServiceAccountToken accessToken = vertexAiAccessTokenService.getAccessToken(
                relayContext.getSelectedChannel().getId(), channelKey);
        String projectId = accessToken.getCredentials().getProjectId();
        authenticationHeaders.setBearerAuth(accessToken.getAccessToken());
        authenticationHeaders.set("x-goog-user-project", projectId);
        return vertexAiUrlBuilder.buildOpenSourceChatCompletionsUrlWithServiceAccount(
                relayContext.getSelectedChannel(), relayContext.getUpstreamModel(), projectId);
    }

    private String serializeBody(RelayOverrideResult overrideResult) {
        try {
            return objectMapper.writeValueAsString(overrideResult.getRequestBody());
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to serialize Vertex AI OpenSource request");
        }
    }

    private void applyRequestHeaders(HttpHeaders headers,
                                     HttpHeaders authenticationHeaders,
                                     Map<String, String> overrideHeaders) {
        headers.putAll(authenticationHeaders);
        // 显式覆盖最后应用，保持 Go channel.DoApiRequest 的最高优先级。
        headerOverrideEngine.apply(headers, overrideHeaders);
    }

    private void applyStreamRequestHeaders(HttpRequest.Builder requestBuilder,
                                           HttpHeaders authenticationHeaders,
                                           Map<String, String> overrideHeaders) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.TEXT_EVENT_STREAM));
        // 请求头覆盖最后执行，与非流式及 Go 渠道头覆盖优先级一致。
        applyRequestHeaders(headers, authenticationHeaders, overrideHeaders);
        headers.forEach((headerName, values) -> values.forEach(
                value -> requestBuilder.setHeader(headerName, value)));
    }

    private HttpHeaders filterResponseHeaders(HttpHeaders upstreamHeaders) {
        HttpHeaders responseHeaders = new HttpHeaders();
        // 避免透传 Google 内部头或可能包含敏感信息的上游头。
        upstreamHeaders.forEach((headerName, values) -> {
            if (!RESPONSE_HEADER_ALLOWLIST.contains(headerName.toLowerCase(Locale.ROOT))) {
                return;
            }
            values.forEach(value -> responseHeaders.add(headerName, value));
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
        upstreamResponse.headers().map().forEach((headerName, values) ->
                values.forEach(value -> headers.add(headerName, value)));
        return headers;
    }

    private boolean isSuccessfulStatus(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }

    private boolean isEventStreamResponse(HttpHeaders headers) {
        MediaType contentType = headers.getContentType();
        return contentType != null && contentType.isCompatibleWith(MediaType.TEXT_EVENT_STREAM);
    }

    private String readResponseBody(InputStream bodyStream) throws java.io.IOException {
        if (bodyStream == null) {
            return "";
        }
        return new String(bodyStream.readAllBytes(), StandardCharsets.UTF_8);
    }

    private String resolveUpstreamRequestId(HttpHeaders headers) {
        String requestId = headers.getFirst("x-goog-request-id");
        if (requestId == null || requestId.isBlank()) {
            requestId = headers.getFirst("x-request-id");
        }
        if (requestId == null || requestId.isBlank()) {
            requestId = headers.getFirst("request-id");
        }
        return requestId == null || requestId.isBlank() ? null : requestId.trim();
    }
}
