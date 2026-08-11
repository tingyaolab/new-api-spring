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
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.AnthropicSettingsResolver;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

/** Vertex AI Claude 非流式 rawPredict 上游适配器。 */
@Service
public class VertexClaudeNativeAdapter implements RelayNonStreamUpstreamClient, RelayStreamUpstreamClient {

    private static final String VERTEX_ANTHROPIC_VERSION = "vertex-2023-10-16";
    // 仅透传客户端可用于诊断或限流的 Vertex 响应头。
    private static final Set<String> RESPONSE_HEADER_ALLOWLIST = Set.of(
            HttpHeaders.CONTENT_TYPE.toLowerCase(Locale.ROOT),
            HttpHeaders.CACHE_CONTROL.toLowerCase(Locale.ROOT),
            HttpHeaders.RETRY_AFTER.toLowerCase(Locale.ROOT),
            "request-id",
            "x-request-id",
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
    private final AnthropicSettingsResolver anthropicSettingsResolver;

    public VertexClaudeNativeAdapter(WebClient.Builder webClientBuilder,
                                     HttpClient upstreamHttpClient,
                                     ObjectMapper objectMapper,
                                     ChannelKeyCodec channelKeyCodec,
                                     VertexAiAccessTokenService vertexAiAccessTokenService,
                                     VertexAiSettingsResolver vertexAiSettingsResolver,
                                     VertexAiUrlBuilder vertexAiUrlBuilder,
                                     ParamOverrideEngine paramOverrideEngine,
                                     HeaderOverrideEngine headerOverrideEngine,
                                     AnthropicSettingsResolver anthropicSettingsResolver) {
        this.webClientBuilder = webClientBuilder;
        this.upstreamHttpClient = upstreamHttpClient;
        this.objectMapper = objectMapper;
        this.channelKeyCodec = channelKeyCodec;
        this.vertexAiAccessTokenService = vertexAiAccessTokenService;
        this.vertexAiSettingsResolver = vertexAiSettingsResolver;
        this.vertexAiUrlBuilder = vertexAiUrlBuilder;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
        this.anthropicSettingsResolver = anthropicSettingsResolver;
    }

    @Override
    public RelayHttpResponse invoke(RelayContext relayContext) {
        // 分派器允许所有 Vertex 渠道进入，本适配器再收紧到 Claude 模式。
        validateVertexClaudeChannel(relayContext);
        String channelKey = resolveChannelKey(relayContext);
        RelayOverrideResult overrideResult = prepareUpstreamRequest(relayContext);
        String serializedBody = serializeBody(overrideResult);
        Map<String, String> overrideHeaders = resolveOverrideHeaders(relayContext, overrideResult, channelKey);
        HttpHeaders authenticationHeaders = new HttpHeaders();
        String upstreamUrl = buildUpstreamUrl(relayContext, channelKey, false, authenticationHeaders);

        return webClientBuilder.build()
                .post()
                .uri(upstreamUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .headers(headers -> applyRequestHeaders(
                        headers, relayContext, authenticationHeaders, overrideHeaders))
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
                        ErrorCode.BAD_GATEWAY, "Vertex AI Claude upstream request failed"))
                .blockOptional()
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR,
                        "Vertex AI Claude upstream response is empty"));
    }

    @Override
    public RelayStreamUpstreamResponse openStream(RelayContext relayContext) {
        // 流式与非流式共用请求转换，避免两条链路的 Vertex body 语义漂移。
        validateVertexClaudeChannel(relayContext);
        String channelKey = resolveChannelKey(relayContext);
        RelayOverrideResult overrideResult = prepareUpstreamRequest(relayContext);
        String serializedBody = serializeBody(overrideResult);
        Map<String, String> overrideHeaders = resolveOverrideHeaders(relayContext, overrideResult, channelKey);
        HttpHeaders authenticationHeaders = new HttpHeaders();
        String upstreamUrl = buildUpstreamUrl(relayContext, channelKey, true, authenticationHeaders);

        try {
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(upstreamUrl))
                    .POST(HttpRequest.BodyPublishers.ofString(serializedBody));
            applyStreamRequestHeaders(requestBuilder, relayContext, authenticationHeaders, overrideHeaders);
            HttpResponse<InputStream> upstreamResponse = upstreamHttpClient.send(
                    requestBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());
            HttpHeaders upstreamHeaders = toSpringHeaders(upstreamResponse);
            org.springframework.http.HttpStatusCode statusCode = org.springframework.http.HttpStatusCode.valueOf(
                    upstreamResponse.statusCode());
            String upstreamRequestId = resolveUpstreamRequestId(upstreamHeaders);
            if (!isSuccessfulStatus(statusCode.value())) {
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            statusCode,
                            filterResponseHeaders(upstreamHeaders),
                            readResponseBody(bodyStream),
                            "Vertex AI Claude upstream returned non-2xx response before stream started",
                            upstreamRequestId
                    );
                }
            }
            if (!isEventStreamResponse(upstreamHeaders)) {
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            statusCode,
                            filterResponseHeaders(upstreamHeaders),
                            readResponseBody(bodyStream),
                            "Vertex AI Claude upstream returned non-sse content-type for stream request",
                            upstreamRequestId
                    );
                }
            }
            // Vertex Claude 流使用原生 Anthropic 事件，可直接交由既有状态机收尾。
            return RelayStreamUpstreamResponse.stream(
                    statusCode,
                    buildStreamResponseHeaders(upstreamHeaders),
                    upstreamResponse.body(),
                    upstreamRequestId
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex AI Claude upstream stream request failed");
        }
    }

    private void validateVertexClaudeChannel(RelayContext relayContext) {
        if (relayContext == null || relayContext.getSelectedChannel() == null
                || !vertexAiSettingsResolver.isVertexChannel(relayContext.getSelectedChannel())) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED,
                    "Vertex AI Claude adapter requires a Vertex AI channel");
        }
        // Vertex 同一渠道按上游模型决定协议模式，OpenSource 留待后续子步处理。
        VertexAiRequestMode requestMode = vertexAiSettingsResolver.resolveRequestMode(relayContext.getUpstreamModel());
        if (requestMode != VertexAiRequestMode.CLAUDE) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED,
                    "Vertex AI Messages only supports Claude models");
        }
    }

    private String resolveChannelKey(RelayContext relayContext) {
        // 重试时优先使用已选中的具体密钥，避免重新解码导致密钥漂移。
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

        // Go 的 Vertex Claude 请求将模型放在 URL，body 保持 Anthropic 其余字段。
        ObjectNode vertexRequest = objectNode.deepCopy();
        vertexRequest.remove("model");
        vertexRequest.put("anthropic_version", VERTEX_ANTHROPIC_VERSION);
        applyDefaultMaxTokens(vertexRequest, relayContext.getUpstreamModel());
        return paramOverrideEngine.apply(relayContext, vertexRequest);
    }

    private void applyDefaultMaxTokens(ObjectNode requestBody, String upstreamModel) {
        // 默认值必须在模型映射后按 Vertex 上游模型查询。
        JsonNode maxTokensNode = requestBody.get("max_tokens");
        if (maxTokensNode == null || maxTokensNode.isNull() || maxTokensNode.asInt() == 0) {
            requestBody.put("max_tokens", anthropicSettingsResolver.resolveDefaultMaxTokens(upstreamModel));
        }
    }

    private String serializeBody(RelayOverrideResult overrideResult) {
        try {
            // 参数覆盖后的对象才是实际发送给 Vertex 的请求体。
            return objectMapper.writeValueAsString(overrideResult.getRequestBody());
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to serialize Vertex AI Claude request");
        }
    }

    private Map<String, String> resolveOverrideHeaders(RelayContext relayContext,
                                                       RelayOverrideResult overrideResult,
                                                       String channelKey) {
        // 请求头覆盖需要与其他 Relay 渠道保持相同的占位符解析语义。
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
                                    boolean stream,
                                    HttpHeaders authenticationHeaders) {
        VertexAiChannelSettings channelSettings = vertexAiSettingsResolver.resolve(
                relayContext.getSelectedChannel(), relayContext.getUpstreamModel());
        if (channelSettings.isApiKeyMode()) {
            return vertexAiUrlBuilder.buildClaudeRawPredictUrl(
                    relayContext.getSelectedChannel(), relayContext.getUpstreamModel(), stream, channelKey);
        }

        // 服务账号模式的项目 ID 同时决定 URL 路径和计费归属请求头。
        VertexAiServiceAccountToken accessToken = vertexAiAccessTokenService.getAccessToken(
                relayContext.getSelectedChannel().getId(), channelKey);
        String projectId = accessToken.getCredentials().getProjectId();
        authenticationHeaders.setBearerAuth(accessToken.getAccessToken());
        authenticationHeaders.set("x-goog-user-project", projectId);
        return vertexAiUrlBuilder.buildClaudeRawPredictUrlWithServiceAccount(
                relayContext.getSelectedChannel(), relayContext.getUpstreamModel(), stream, projectId);
    }

    private void applyRequestHeaders(HttpHeaders headers,
                                     RelayContext relayContext,
                                     HttpHeaders authenticationHeaders,
                                     Map<String, String> overrideHeaders) {
        headers.putAll(authenticationHeaders);
        copyOptionalRequestHeader(headers, relayContext, "anthropic-beta");
        anthropicSettingsResolver.appendModelHeaders(relayContext.getRequestModel(), headers);
        // Header override 保持最高优先级，与 Go 的 channel.DoApiRequest 顺序一致。
        headerOverrideEngine.apply(headers, overrideHeaders);
    }

    private void applyStreamRequestHeaders(HttpRequest.Builder requestBuilder,
                                           RelayContext relayContext,
                                           HttpHeaders authenticationHeaders,
                                           Map<String, String> overrideHeaders) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(java.util.List.of(MediaType.TEXT_EVENT_STREAM));
        applyRequestHeaders(headers, relayContext, authenticationHeaders, overrideHeaders);
        // 通过 setHeader 保证显式覆盖能替换默认的 SSE 协商头。
        headers.forEach((headerName, values) -> values.forEach(
                value -> requestBuilder.setHeader(headerName, value)));
    }

    private void copyOptionalRequestHeader(HttpHeaders targetHeaders,
                                           RelayContext relayContext,
                                           String headerName) {
        // Vertex Claude 只继承 beta 扩展，协议版本固定在请求体中。
        Map<String, String> requestHeaders = relayContext.getValidatedRequest().getRequestHeaders();
        if (requestHeaders == null) {
            return;
        }
        for (Map.Entry<String, String> requestHeader : requestHeaders.entrySet()) {
            if (headerName.equalsIgnoreCase(requestHeader.getKey())
                    && requestHeader.getValue() != null
                    && !requestHeader.getValue().isBlank()) {
                targetHeaders.set(headerName, requestHeader.getValue().trim());
                return;
            }
        }
    }

    private HttpHeaders filterResponseHeaders(HttpHeaders upstreamHeaders) {
        // 上游原始 body 直接返回，响应头仍按最小暴露原则过滤。
        HttpHeaders responseHeaders = new HttpHeaders();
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
        // 只有确认上游协商为 SSE 后，响应体才能交给流式事件处理器。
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
        // Vertex 优先使用 Google 请求 ID，再回退通用 Anthropic 兼容头。
        String requestId = headers.getFirst("x-goog-request-id");
        if (requestId == null || requestId.isBlank()) {
            requestId = headers.getFirst("request-id");
        }
        if (requestId == null || requestId.isBlank()) {
            requestId = headers.getFirst("x-request-id");
        }
        return requestId == null || requestId.isBlank() ? null : requestId.trim();
    }
}
