package com.tingyao.ai.newapi.domain.relay.image.replicate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.PreparedNativeImageRequest;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

/** 调用 Replicate 同步等待模式的图片生成接口。 */
@Service
public class ReplicateImageRelayClient {

    private static final Set<String> KNOWN_IMAGE_FIELDS = Set.of(
            "model", "prompt", "n", "size", "quality", "response_format", "style", "user",
            "extra_fields", "background", "moderation", "output_format", "output_compression",
            "partial_images", "stream", "images", "mask", "input_fidelity", "watermark",
            "watermark_enabled", "user_id", "image", "input"
    );
    private static final Set<String> RESPONSE_HEADER_ALLOWLIST = Set.of(
            HttpHeaders.CONTENT_TYPE.toLowerCase(Locale.ROOT),
            HttpHeaders.CACHE_CONTROL.toLowerCase(Locale.ROOT),
            HttpHeaders.RETRY_AFTER.toLowerCase(Locale.ROOT),
            "x-request-id", "request-id"
    );

    private final ObjectMapper objectMapper;
    private final ParamOverrideEngine paramOverrideEngine;
    private final HeaderOverrideEngine headerOverrideEngine;
    private final HttpClient httpClient;

    @Autowired
    public ReplicateImageRelayClient(ObjectMapper objectMapper,
                                     ParamOverrideEngine paramOverrideEngine,
                                     HeaderOverrideEngine headerOverrideEngine) {
        this(objectMapper, paramOverrideEngine, headerOverrideEngine,
                HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build());
    }

    ReplicateImageRelayClient(ObjectMapper objectMapper,
                              ParamOverrideEngine paramOverrideEngine,
                              HeaderOverrideEngine headerOverrideEngine,
                              HttpClient httpClient) {
        this.objectMapper = objectMapper;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
        this.httpClient = httpClient;
    }

    public RelayHttpResponse invoke(ImageRelayContext imageRelayContext) {
        PreparedNativeImageRequest preparedRequest = prepareRequest(imageRelayContext);
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(preparedRequest.getUrl()))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + imageRelayContext.getUsingKey())
                .header("Prefer", "wait")
                .POST(HttpRequest.BodyPublishers.ofString(preparedRequest.getBody(), StandardCharsets.UTF_8));
        headerOverrideEngine.apply(requestBuilder, preparedRequest.getOverrideHeaders());
        HttpResponse<String> upstreamResponse = execute(requestBuilder.build());
        // Replicate 的同步等待模式用 201 表示成功创建且已完成。
        if (upstreamResponse.statusCode() != 200 && upstreamResponse.statusCode() != 201) {
            return rawResponse(upstreamResponse);
        }
        return normalizedResponse(upstreamResponse, imageRelayContext);
    }

    PreparedNativeImageRequest prepareRequest(ImageRelayContext imageRelayContext) {
        try {
            JsonNode rootNode = imageRelayContext.getValidatedRequest().getRootNode();
            if (rootNode == null || !rootNode.isObject()) {
                throw invalidInput();
            }
            String prompt = imageRelayContext.getValidatedRequest().getRequest().getPrompt();
            if (prompt == null || prompt.isBlank()) {
                throw invalidInput();
            }
            ObjectNode inputNode = objectMapper.createObjectNode();
            inputNode.put("prompt", prompt);
            // OpenAI 字段先转换，再由原生扩展字段覆盖。
            applySize(inputNode, imageRelayContext.getValidatedRequest().getRequest().getSize());
            applyStandardFields(inputNode, rootNode, imageRelayContext);
            mergeExtraFields(inputNode, rootNode);

            ObjectNode requestBody = objectMapper.createObjectNode();
            // Replicate prediction 固定使用 input 包装参数。
            requestBody.set("input", inputNode);
            RelayOverrideResult overrideResult = paramOverrideEngine.apply(imageRelayContext, requestBody);
            Map<String, String> overrideHeaders = headerOverrideEngine.resolve(
                    imageRelayContext.getSelectedChannel().getHeaderOverride(),
                    overrideResult.getRuntimeHeaders(),
                    imageRelayContext.getRequestHeaders(),
                    imageRelayContext.getUsingKey(),
                    false,
                    overrideResult.isRuntimeHeadersFinal()
            );
            String url = resolveUrl(imageRelayContext);
            URI.create(url);
            return new PreparedNativeImageRequest(
                    url, objectMapper.writeValueAsString(overrideResult.getRequestBody()), overrideHeaders);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw upstreamFailure(ErrorCode.SYSTEM_ERROR);
        }
    }

    private void applyStandardFields(ObjectNode inputNode,
                                     JsonNode rootNode,
                                     ImageRelayContext imageRelayContext) {
        JsonNode outputFormatNode = rootNode.get("output_format");
        if (outputFormatNode != null && outputFormatNode.isTextual()
                && !outputFormatNode.textValue().isBlank()) {
            inputNode.put("output_format", outputFormatNode.textValue());
        }
        Integer imageCount = imageRelayContext.getValidatedRequest().getRequest().getN();
        if (imageCount != null && imageCount > 0) {
            // OpenAI n 对应 Flux num_outputs。
            inputNode.put("num_outputs", imageCount);
        }
        String quality = imageRelayContext.getValidatedRequest().getRequest().getQuality();
        if ("hd".equalsIgnoreCase(quality) || "high".equalsIgnoreCase(quality)) {
            // Go 将高质量请求映射为提示词增强。
            inputNode.put("prompt_upsampling", true);
        }
    }

    private void mergeExtraFields(ObjectNode inputNode, JsonNode rootNode) {
        JsonNode extraFieldsNode = rootNode.get("extra_fields");
        if (extraFieldsNode != null && !extraFieldsNode.isNull()) {
            if (!extraFieldsNode.isObject()) {
                throw invalidInput();
            }
            // extra_fields 直接展开到 Flux input。
            extraFieldsNode.fields().forEachRemaining(field -> inputNode.set(field.getKey(), field.getValue()));
        }
        JsonNode configuredInputNode = rootNode.get("input");
        if (configuredInputNode != null && !configuredInputNode.isNull() && !configuredInputNode.isObject()) {
            throw invalidInput();
        }
        Iterator<Map.Entry<String, JsonNode>> fields = rootNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if ("input".equals(field.getKey()) && field.getValue().isObject()) {
                // 显式 input 拥有更高优先级。
                field.getValue().fields().forEachRemaining(input -> inputNode.set(input.getKey(), input.getValue()));
                continue;
            }
            if (!KNOWN_IMAGE_FIELDS.contains(field.getKey())) {
                // 未知顶层字段按 Go Extra 规则下沉。
                inputNode.set(field.getKey(), field.getValue());
            }
        }
    }

    private void applySize(ObjectNode inputNode, String size) {
        if (size == null || size.isBlank()) {
            return;
        }
        int separator = size.indexOf('x');
        if (separator <= 0 || separator == size.length() - 1) {
            return;
        }
        try {
            int width = Integer.parseInt(size.substring(0, separator).trim());
            int height = Integer.parseInt(size.substring(separator + 1).trim());
            // 标准尺寸优先转为 Flux 支持的宽高比。
            String aspectRatio = resolveAspectRatio(width, height);
            inputNode.put("aspect_ratio", aspectRatio);
            if ("custom".equals(aspectRatio)) {
                inputNode.put("width", normalizeDimension(width));
                inputNode.put("height", normalizeDimension(height));
            }
        } catch (NumberFormatException ignored) {
            // Go 对无法解析的尺寸保持忽略，不阻断 Replicate 请求。
        }
    }

    private String resolveAspectRatio(int width, int height) {
        if (width == height) {
            return "1:1";
        }
        Map<String, String> supportedRatios = Map.ofEntries(
                Map.entry("1792:1024", "16:9"), Map.entry("1024:1792", "9:16"),
                Map.entry("1536:1024", "3:2"), Map.entry("1024:1536", "2:3")
        );
        String exactRatio = supportedRatios.get(width + ":" + height);
        if (exactRatio != null) {
            return exactRatio;
        }
        // 非标准尺寸先尝试约分为受支持比例。
        int divisor = greatestCommonDivisor(width, height);
        String reducedRatio = width / divisor + ":" + height / divisor;
        return Set.of("1:1", "16:9", "9:16", "3:2", "2:3", "4:5", "5:4", "3:4", "4:3")
                .contains(reducedRatio) ? reducedRatio : "custom";
    }

    private int greatestCommonDivisor(int left, int right) {
        int a = Math.abs(left);
        int b = Math.abs(right);
        while (b != 0) {
            int remainder = a % b;
            a = b;
            b = remainder;
        }
        return Math.max(a, 1);
    }

    private int normalizeDimension(int value) {
        // Flux 自定义尺寸限制为 256..1440 且对齐 32。
        int bounded = Math.max(256, Math.min(1440, value));
        int remainder = bounded % 32;
        if (remainder != 0) {
            bounded = remainder >= 16 ? bounded + 32 - remainder : bounded - remainder;
        }
        return Math.max(256, Math.min(1440, bounded));
    }

    private String resolveUrl(ImageRelayContext imageRelayContext) {
        String baseUrl = imageRelayContext.getSelectedChannel().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw upstreamFailure(ErrorCode.SYSTEM_ERROR);
        }
        // 映射后的模型直接进入 prediction 路径。
        return trimTrailingSlash(baseUrl.trim()) + "/v1/models/"
                + imageRelayContext.getUpstreamModel() + "/predictions";
    }

    private RelayHttpResponse normalizedResponse(HttpResponse<String> upstreamResponse,
                                                 ImageRelayContext imageRelayContext) {
        try {
            JsonNode rootNode = objectMapper.readTree(upstreamResponse.body());
            // prediction 必须已完成且不存在 error。
            validatePrediction(rootNode);
            List<String> outputUrls = extractOutputUrls(rootNode.path("output"));
            if (outputUrls.isEmpty()) {
                throw upstreamFailure(ErrorCode.BAD_GATEWAY);
            }
            boolean base64Response = "b64_json".equalsIgnoreCase(
                    rootValue(imageRelayContext, "response_format"));
            ObjectNode responseBody = objectMapper.createObjectNode();
            responseBody.put("created", Instant.now().getEpochSecond());
            ArrayNode dataNode = responseBody.putArray("data");
            for (String outputUrl : outputUrls) {
                ObjectNode imageNode = dataNode.addObject();
                if (base64Response) {
                    // b64_json 不向客户端暴露临时 URL。
                    imageNode.put("b64_json", downloadAsBase64(outputUrl));
                } else {
                    imageNode.put("url", outputUrl);
                }
            }
            HttpHeaders responseHeaders = filterResponseHeaders(upstreamResponse.headers().map());
            responseHeaders.setContentType(MediaType.APPLICATION_JSON);
            return new RelayHttpResponse(
                    HttpStatusCode.valueOf(200), responseHeaders,
                    objectMapper.writeValueAsString(responseBody), resolveRequestId(responseHeaders));
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
    }

    private void validatePrediction(JsonNode rootNode) {
        JsonNode errorNode = rootNode.path("error");
        if (!errorNode.isMissingNode() && !errorNode.isNull()) {
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
        String status = rootNode.path("status").asText("");
        if (!status.isBlank() && !"succeeded".equalsIgnoreCase(status)) {
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
    }

    private List<String> extractOutputUrls(JsonNode outputNode) {
        List<String> urls = new java.util.ArrayList<>();
        // Replicate output 同时兼容单字符串和字符串数组。
        if (outputNode.isTextual() && !outputNode.textValue().isBlank()) {
            urls.add(outputNode.textValue().trim());
        } else if (outputNode.isArray()) {
            outputNode.forEach(item -> {
                if (item.isTextual() && !item.textValue().isBlank()) {
                    urls.add(item.textValue().trim());
                }
            });
        }
        return urls;
    }

    private String downloadAsBase64(String imageUrl) {
        try {
            // 默认客户端跟随 CDN 重定向。
            HttpRequest request = HttpRequest.newBuilder().uri(URI.create(imageUrl)).GET().build();
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw upstreamFailure(ErrorCode.BAD_GATEWAY);
            }
            return Base64.getEncoder().encodeToString(response.body());
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
    }

    private String rootValue(ImageRelayContext imageRelayContext, String fieldName) {
        JsonNode valueNode = imageRelayContext.getValidatedRequest().getRootNode().get(fieldName);
        return valueNode != null && valueNode.isTextual() ? valueNode.textValue() : null;
    }

    private RelayHttpResponse rawResponse(HttpResponse<String> upstreamResponse) {
        HttpHeaders headers = filterResponseHeaders(upstreamResponse.headers().map());
        return new RelayHttpResponse(
                HttpStatusCode.valueOf(upstreamResponse.statusCode()), headers,
                upstreamResponse.body(), resolveRequestId(headers));
    }

    private HttpHeaders filterResponseHeaders(Map<String, List<String>> upstreamHeaders) {
        HttpHeaders headers = new HttpHeaders();
        upstreamHeaders.forEach((name, values) -> {
            String normalizedName = name.toLowerCase(Locale.ROOT);
            // 丢弃连接级与平台私有响应头。
            if (!RESPONSE_HEADER_ALLOWLIST.contains(normalizedName)
                    && !normalizedName.startsWith("x-ratelimit-")
                    && !normalizedName.startsWith("ratelimit-")) {
                return;
            }
            values.forEach(value -> headers.add(name, value));
        });
        return headers;
    }

    private String resolveRequestId(HttpHeaders headers) {
        String requestId = headers.getFirst("x-request-id");
        if (requestId == null || requestId.isBlank()) {
            requestId = headers.getFirst("request-id");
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

    private String trimTrailingSlash(String value) {
        String normalized = value;
        // 避免 prediction URL 出现双斜杠。
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private I18nBusinessException invalidInput() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }

    private I18nBusinessException upstreamFailure(ErrorCode errorCode) {
        return new I18nBusinessException(errorCode, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }
}
