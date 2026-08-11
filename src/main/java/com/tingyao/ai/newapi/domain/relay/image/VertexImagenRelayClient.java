package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiChannelSettings;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiSettingsResolver;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiUrlBuilder;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.PreparedVertexImagenRequest;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

/** 调用 Vertex Imagen，并将 predict 响应转换为 OpenAI images/generations 协议。 */
@Service
public class VertexImagenRelayClient {

    private final ObjectMapper objectMapper;
    private final VertexAiAccessTokenService vertexAiAccessTokenService;
    private final VertexAiSettingsResolver vertexAiSettingsResolver;
    private final VertexAiUrlBuilder vertexAiUrlBuilder;
    private final ParamOverrideEngine paramOverrideEngine;
    private final HeaderOverrideEngine headerOverrideEngine;
    private final HttpClient httpClient;
    private final Clock clock;

    @Autowired
    public VertexImagenRelayClient(ObjectMapper objectMapper,
                                   VertexAiAccessTokenService vertexAiAccessTokenService,
                                   VertexAiSettingsResolver vertexAiSettingsResolver,
                                   VertexAiUrlBuilder vertexAiUrlBuilder,
                                   ParamOverrideEngine paramOverrideEngine,
                                   HeaderOverrideEngine headerOverrideEngine) {
        this(
                objectMapper,
                vertexAiAccessTokenService,
                vertexAiSettingsResolver,
                vertexAiUrlBuilder,
                paramOverrideEngine,
                headerOverrideEngine,
                HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build(),
                Clock.systemUTC()
        );
    }

    VertexImagenRelayClient(ObjectMapper objectMapper,
                            VertexAiAccessTokenService vertexAiAccessTokenService,
                            VertexAiSettingsResolver vertexAiSettingsResolver,
                            VertexAiUrlBuilder vertexAiUrlBuilder,
                            ParamOverrideEngine paramOverrideEngine,
                            HeaderOverrideEngine headerOverrideEngine,
                            HttpClient httpClient,
                            Clock clock) {
        this.objectMapper = objectMapper;
        this.vertexAiAccessTokenService = vertexAiAccessTokenService;
        this.vertexAiSettingsResolver = vertexAiSettingsResolver;
        this.vertexAiUrlBuilder = vertexAiUrlBuilder;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
        this.httpClient = httpClient;
        this.clock = clock;
    }

    public RelayHttpResponse invoke(ImageRelayContext imageRelayContext) {
        PreparedVertexImagenRequest preparedRequest = prepareRequest(imageRelayContext);
        // Imagen 不支持流式响应，统一使用单次 JSON POST。
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(preparedRequest.getUrl()))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(preparedRequest.getBody(), StandardCharsets.UTF_8));
        preparedRequest.getTargetHeaders().forEach(requestBuilder::setHeader);
        headerOverrideEngine.apply(requestBuilder, preparedRequest.getOverrideHeaders());
        HttpResponse<String> upstreamResponse = execute(requestBuilder.build());
        return convertResponse(upstreamResponse);
    }

    private PreparedVertexImagenRequest prepareRequest(ImageRelayContext imageRelayContext) {
        try {
            // 参数覆盖作用于已转换的 Vertex 请求体，避免泄露 OpenAI 协议字段。
            ObjectNode sourceBody = buildVertexRequestBody(imageRelayContext);
            RelayOverrideResult overrideResult = paramOverrideEngine.apply(imageRelayContext, sourceBody);
            Map<String, String> overrideHeaders = headerOverrideEngine.resolve(
                    imageRelayContext.getSelectedChannel().getHeaderOverride(),
                    overrideResult.getRuntimeHeaders(),
                    imageRelayContext.getRequestHeaders(),
                    imageRelayContext.getUsingKey(),
                    false,
                    overrideResult.isRuntimeHeadersFinal()
            );
            Map<String, String> targetHeaders = buildTargetHeaders(imageRelayContext);
            return new PreparedVertexImagenRequest(
                    resolveUpstreamUrl(imageRelayContext, targetHeaders),
                    objectMapper.writeValueAsString(overrideResult.getRequestBody()),
                    targetHeaders,
                    overrideHeaders
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to build Vertex Imagen upstream request");
        }
    }

    private ObjectNode buildVertexRequestBody(ImageRelayContext imageRelayContext) {
        ObjectNode rootNode = objectMapper.createObjectNode();
        ArrayNode instances = rootNode.putArray("instances");
        String prompt = imageRelayContext.getValidatedRequest().getRequest().getPrompt();
        instances.addObject().put("prompt", prompt == null ? "" : prompt);
        ObjectNode parameters = rootNode.putObject("parameters");
        // sampleCount 使用已在入口限制到 1..128 的 n。
        parameters.put("sampleCount", imageRelayContext.getValidatedRequest().getRequest().getN());
        parameters.put("aspectRatio", resolveAspectRatio(imageRelayContext.getValidatedRequest().getRequest().getSize()));
        parameters.put("personGeneration", "allow_adult");
        String quality = imageRelayContext.getValidatedRequest().getRequest().getQuality();
        if (quality != null && !quality.isEmpty()) {
            parameters.put("imageSize", resolveImageSize(quality));
        }
        return rootNode;
    }

    private Map<String, String> buildTargetHeaders(ImageRelayContext imageRelayContext) {
        VertexAiChannelSettings settings = vertexAiSettingsResolver.resolve(
                imageRelayContext.getSelectedChannel(), imageRelayContext.getUpstreamModel()
        );
        if (settings.isApiKeyMode()) {
            // API key 由 URL query 传递，不额外写认证头。
            return Map.of();
        }
        VertexAiServiceAccountToken token = vertexAiAccessTokenService.getAccessToken(
                imageRelayContext.getSelectedChannel().getId(), imageRelayContext.getUsingKey()
        );
        Map<String, String> targetHeaders = new LinkedHashMap<>();
        // 服务账号调用必须同时携带 Bearer token 与计费项目。
        targetHeaders.put(HttpHeaders.AUTHORIZATION, "Bearer " + token.getAccessToken());
        targetHeaders.put("x-goog-user-project", token.getCredentials().getProjectId());
        return targetHeaders;
    }

    private String resolveUpstreamUrl(ImageRelayContext imageRelayContext, Map<String, String> targetHeaders) {
        VertexAiChannelSettings settings = vertexAiSettingsResolver.resolve(
                imageRelayContext.getSelectedChannel(), imageRelayContext.getUpstreamModel()
        );
        if (settings.isApiKeyMode()) {
            return vertexAiUrlBuilder.buildImagenPredictUrl(
                    imageRelayContext.getSelectedChannel(), imageRelayContext.getUpstreamModel(), imageRelayContext.getUsingKey()
            );
        }
        // x-goog-user-project 与 URL 中 project 必须来自同一服务账号。
        String projectId = targetHeaders.get("x-goog-user-project");
        return vertexAiUrlBuilder.buildImagenPredictUrlWithServiceAccount(
                imageRelayContext.getSelectedChannel(), imageRelayContext.getUpstreamModel(), projectId
        );
    }

    private RelayHttpResponse convertResponse(HttpResponse<String> upstreamResponse) {
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.setContentType(MediaType.APPLICATION_JSON);
        String upstreamRequestId = resolveUpstreamRequestId(upstreamResponse.headers().map());
        if (upstreamResponse.statusCode() != 200) {
            // Go 的图像 Relay 仅将 200 视为 Imagen 成功响应。
            return new RelayHttpResponse(
                    HttpStatusCode.valueOf(upstreamResponse.statusCode()),
                    responseHeaders,
                    upstreamResponse.body(),
                    upstreamRequestId
            );
        }
        try {
            JsonNode rootNode = objectMapper.readTree(upstreamResponse.body());
            JsonNode predictions = rootNode == null ? null : rootNode.get("predictions");
            if (predictions == null || !predictions.isArray() || predictions.isEmpty()) {
                throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex Imagen upstream response is invalid");
            }
            ObjectNode openAiResponse = objectMapper.createObjectNode();
            openAiResponse.put("created", Instant.now(clock).getEpochSecond());
            ArrayNode data = openAiResponse.putArray("data");
            for (JsonNode prediction : predictions) {
                // RAI 过滤项不向客户端输出，也不计入 258 token 使用量。
                if (!prediction.path("raiFilteredReason").asText("").isEmpty()) {
                    continue;
                }
                String imageBytes = prediction.path("bytesBase64Encoded").asText("");
                data.addObject().put("b64_json", imageBytes);
            }
            return new RelayHttpResponse(
                    HttpStatusCode.valueOf(200), responseHeaders, objectMapper.writeValueAsString(openAiResponse), upstreamRequestId
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex Imagen upstream response is invalid");
        }
    }

    private HttpResponse<String> execute(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex Imagen upstream request was interrupted");
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Vertex Imagen upstream request failed");
        }
    }

    private String resolveAspectRatio(String size) {
        // 未列出的 x 尺寸与 Go 一样回退到 1:1，冒号比例则原样透传。
        String normalizedSize = normalize(size);
        return switch (normalizedSize) {
            case "1536x1024" -> "3:2";
            case "1024x1536" -> "2:3";
            case "1024x1792" -> "9:16";
            case "1792x1024" -> "16:9";
            case "" , "256x256", "512x512", "1024x1024" -> "1:1";
            default -> normalizedSize.contains(":") ? normalizedSize : "1:1";
        };
    }

    private String resolveImageSize(String quality) {
        // 质量值区分大小写，严格保持 Go 的 switch 行为。
        return "hd".equals(quality) || "high".equals(quality) || "2K".equals(quality)
                ? "2K" : "1K";
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    private String resolveUpstreamRequestId(Map<String, java.util.List<String>> headers) {
        for (Map.Entry<String, java.util.List<String>> entry : headers.entrySet()) {
            String name = entry.getKey();
            if (!"x-request-id".equalsIgnoreCase(name) && !"request-id".equalsIgnoreCase(name)) {
                continue;
            }
            if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                return entry.getValue().get(0);
            }
        }
        return null;
    }

}
