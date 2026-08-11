package com.tingyao.ai.newapi.domain.relay.image.openai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.azure.config.AzureChannelProperties;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.PreparedOpenAiImageRequest;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

/** 调用 OpenAI-compatible 图片生成接口。 */
@Service
public class OpenAiImageRelayClient {

    private static final String IMAGE_GENERATION_PATH = "/v1/images/generations";
    private static final String AZURE_IMAGE_GENERATION_PATH = "/images/generations";
    private static final String CLOUDFLARE_GATEWAY_PREFIX = "https://gateway.ai.cloudflare.com";
    private static final long AZURE_KEEP_MODEL_DOT_TIME = 1_746_835_200L;
    private static final Set<String> RESPONSE_HEADER_ALLOWLIST = Set.of(
            HttpHeaders.CONTENT_TYPE.toLowerCase(Locale.ROOT),
            HttpHeaders.CACHE_CONTROL.toLowerCase(Locale.ROOT),
            HttpHeaders.RETRY_AFTER.toLowerCase(Locale.ROOT),
            "x-request-id",
            "request-id",
            "openai-processing-ms",
            "openai-version"
    );

    private final ObjectMapper objectMapper;
    private final ParamOverrideEngine paramOverrideEngine;
    private final HeaderOverrideEngine headerOverrideEngine;
    private final AzureChannelProperties azureChannelProperties;
    private final HttpClient httpClient;

    @Autowired
    public OpenAiImageRelayClient(ObjectMapper objectMapper,
                                  ParamOverrideEngine paramOverrideEngine,
                                  HeaderOverrideEngine headerOverrideEngine,
                                  AzureChannelProperties azureChannelProperties) {
        this(objectMapper, paramOverrideEngine, headerOverrideEngine, azureChannelProperties,
                HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build());
    }

    OpenAiImageRelayClient(ObjectMapper objectMapper,
                           ParamOverrideEngine paramOverrideEngine,
                           HeaderOverrideEngine headerOverrideEngine,
                           AzureChannelProperties azureChannelProperties,
                           HttpClient httpClient) {
        this.objectMapper = objectMapper;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
        this.azureChannelProperties = azureChannelProperties;
        this.httpClient = httpClient;
    }

    public RelayHttpResponse invoke(ImageRelayContext imageRelayContext) {
        PreparedOpenAiImageRequest preparedRequest = prepareRequest(imageRelayContext);
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(preparedRequest.getUrl()))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .POST(HttpRequest.BodyPublishers.ofString(preparedRequest.getBody(), StandardCharsets.UTF_8));
        // Azure 与 OpenAI-compatible 使用不同认证头。
        applyAuthentication(requestBuilder, imageRelayContext);
        // 显式 Header Override 与 Go 一样在默认认证头之后生效。
        headerOverrideEngine.apply(requestBuilder, preparedRequest.getOverrideHeaders());
        HttpResponse<String> upstreamResponse = execute(requestBuilder.build());
        return toRelayResponse(upstreamResponse);
    }

    PreparedOpenAiImageRequest prepareRequest(ImageRelayContext imageRelayContext) {
        try {
            // 保留客户端未知字段，兼容平台扩展参数。
            JsonNode sourceNode = imageRelayContext.getValidatedRequest().getRootNode().deepCopy();
            if (!(sourceNode instanceof ObjectNode objectNode)) {
                throw invalidInput();
            }
            // 模型映射先于参数覆盖，保持 Go ImageHelper 的处理顺序。
            objectNode.put("model", imageRelayContext.getUpstreamModel());
            RelayOverrideResult overrideResult = paramOverrideEngine.apply(imageRelayContext, objectNode);
            Map<String, String> overrideHeaders = headerOverrideEngine.resolve(
                    imageRelayContext.getSelectedChannel().getHeaderOverride(),
                    overrideResult.getRuntimeHeaders(),
                    imageRelayContext.getRequestHeaders(),
                    imageRelayContext.getUsingKey(),
                    false,
                    overrideResult.isRuntimeHeadersFinal()
            );
            String upstreamUrl = resolveUpstreamUrl(imageRelayContext);
            // URI 在预构造阶段校验，配置错误才能进入统一退款异常路径。
            URI.create(upstreamUrl);
            return new PreparedOpenAiImageRequest(
                    upstreamUrl,
                    objectMapper.writeValueAsString(overrideResult.getRequestBody()),
                    overrideHeaders
            );
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw upstreamFailure(ErrorCode.SYSTEM_ERROR);
        }
    }

    private String resolveUpstreamUrl(ImageRelayContext imageRelayContext) {
        String baseUrl = imageRelayContext.getSelectedChannel().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw upstreamFailure(ErrorCode.SYSTEM_ERROR);
        }
        String normalizedBaseUrl = trimTrailingSlash(baseUrl.trim());
        if (isAzure(imageRelayContext)) {
            return resolveAzureUpstreamUrl(normalizedBaseUrl, imageRelayContext);
        }
        if (isVolcEngine(imageRelayContext)) {
            // 火山方舟保留 OpenAI 请求体，仅替换固定路径。
            return normalizedBaseUrl + "/api/v3/images/generations";
        }
        // Go 对 Cloudflare AI Gateway 的 OpenAI 路径会移除 /v1 前缀。
        String requestPath = normalizedBaseUrl.startsWith(CLOUDFLARE_GATEWAY_PREFIX)
                ? IMAGE_GENERATION_PATH.substring(3) : IMAGE_GENERATION_PATH;
        return normalizedBaseUrl + requestPath;
    }

    private String resolveAzureUpstreamUrl(String baseUrl, ImageRelayContext imageRelayContext) {
        String deployment = resolveAzureDeployment(imageRelayContext);
        String apiVersion = encodeQueryValue(resolveAzureApiVersion(imageRelayContext));
        String deploymentPath = "/openai/deployments/" + deployment + AZURE_IMAGE_GENERATION_PATH;
        // Azure 经过 Cloudflare Gateway 时，Go 会移除固定 deployments 前缀。
        if (baseUrl.startsWith(CLOUDFLARE_GATEWAY_PREFIX)) {
            deploymentPath = deploymentPath.substring("/openai/deployments".length());
        }
        return baseUrl + deploymentPath + "?api-version=" + apiVersion;
    }

    private String resolveAzureDeployment(ImageRelayContext imageRelayContext) {
        String deployment = imageRelayContext.getUpstreamModel();
        Long createdTime = imageRelayContext.getSelectedChannel().getCreatedTime();
        long effectiveCreatedTime = createdTime == null ? 0L : createdTime;
        // Go 为 2025-05-10 前创建的 Azure 渠道移除 deployment 中的点号。
        return effectiveCreatedTime < AZURE_KEEP_MODEL_DOT_TIME
                ? deployment.replace(".", "") : deployment;
    }

    private String resolveAzureApiVersion(ImageRelayContext imageRelayContext) {
        // 优先级与 Go 一致：请求 query、渠道 other、全局默认值。
        String requestVersion = readQueryParameter(
                imageRelayContext.getValidatedRequest().getRequestPath(), "api-version");
        if (requestVersion != null && !requestVersion.isBlank()) {
            return requestVersion.trim();
        }
        String channelVersion = imageRelayContext.getSelectedChannel().getOther();
        if (channelVersion != null && !channelVersion.isBlank()) {
            return channelVersion.trim();
        }
        String defaultVersion = azureChannelProperties.getDefaultApiVersion();
        return defaultVersion == null || defaultVersion.isBlank()
                ? "2025-04-01-preview" : defaultVersion.trim();
    }

    private String readQueryParameter(String requestPath, String parameterName) {
        if (requestPath == null || requestPath.isBlank()) {
            return null;
        }
        String rawQuery = URI.create(requestPath).getRawQuery();
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }
        for (String pair : rawQuery.split("&")) {
            String[] parts = pair.split("=", 2);
            // 按原始 query 解码，避免重复编码版本字符串。
            String name = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
            if (parameterName.equals(name)) {
                return parts.length == 2
                        ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "";
            }
        }
        return null;
    }

    private String encodeQueryValue(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private String trimTrailingSlash(String value) {
        String normalized = value;
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private void applyAuthentication(HttpRequest.Builder requestBuilder, ImageRelayContext imageRelayContext) {
        if (isAzure(imageRelayContext)) {
            // Azure 不发送 Bearer 与 Organization。
            requestBuilder.header("api-key", imageRelayContext.getUsingKey());
            return;
        }
        requestBuilder.header(HttpHeaders.AUTHORIZATION, "Bearer " + imageRelayContext.getUsingKey());
        String organization = imageRelayContext.getSelectedChannel().getOpenaiOrganization();
        if (organization != null && !organization.isBlank()) {
            requestBuilder.header("OpenAI-Organization", organization.trim());
        }
    }

    private boolean isAzure(ImageRelayContext imageRelayContext) {
        return Integer.valueOf(ChannelConstants.TYPE_AZURE)
                .equals(imageRelayContext.getSelectedChannel().getType());
    }

    private boolean isVolcEngine(ImageRelayContext imageRelayContext) {
        return Integer.valueOf(ChannelConstants.TYPE_VOLC_ENGINE)
                .equals(imageRelayContext.getSelectedChannel().getType());
    }

    private RelayHttpResponse toRelayResponse(HttpResponse<String> upstreamResponse) {
        HttpHeaders responseHeaders = filterResponseHeaders(upstreamResponse.headers().map());
        return new RelayHttpResponse(
                HttpStatusCode.valueOf(upstreamResponse.statusCode()),
                responseHeaders,
                upstreamResponse.body(),
                resolveUpstreamRequestId(responseHeaders)
        );
    }

    private HttpHeaders filterResponseHeaders(Map<String, List<String>> upstreamHeaders) {
        HttpHeaders responseHeaders = new HttpHeaders();
        upstreamHeaders.forEach((headerName, values) -> {
            String normalizedName = headerName.toLowerCase(Locale.ROOT);
            // 只保留内容、请求追踪与限流相关响应头。
            if (!RESPONSE_HEADER_ALLOWLIST.contains(normalizedName)
                    && !normalizedName.startsWith("x-ratelimit-")
                    && !normalizedName.startsWith("ratelimit-")) {
                return;
            }
            values.forEach(value -> responseHeaders.add(headerName, value));
        });
        return responseHeaders;
    }

    private String resolveUpstreamRequestId(HttpHeaders responseHeaders) {
        String requestId = responseHeaders.getFirst("x-request-id");
        if (requestId == null || requestId.isBlank()) {
            requestId = responseHeaders.getFirst("request-id");
        }
        return requestId == null || requestId.isBlank() ? null : requestId.trim();
    }

    private HttpResponse<String> execute(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException exception) {
            // 保留中断语义并触发统一退款。
            Thread.currentThread().interrupt();
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        } catch (IOException exception) {
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
    }

    private I18nBusinessException invalidInput() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }

    private I18nBusinessException upstreamFailure(ErrorCode errorCode) {
        return new I18nBusinessException(errorCode, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }
}
