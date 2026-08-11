package com.tingyao.ai.newapi.domain.relay.image.ali;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.image.ali.config.AliImageRelayProperties;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

/** 调用 Ali DashScope 同步或异步图片生成接口。 */
@Service
public class AliImageRelayClient {

    private static final String SYNC_IMAGE_PATH =
            "/api/v1/services/aigc/multimodal-generation/generation";
    private static final String ASYNC_IMAGE_PATH =
            "/api/v1/services/aigc/text2image/image-synthesis";
    private static final Set<String> RESPONSE_HEADER_ALLOWLIST = Set.of(
            HttpHeaders.CONTENT_TYPE.toLowerCase(Locale.ROOT),
            HttpHeaders.CACHE_CONTROL.toLowerCase(Locale.ROOT),
            HttpHeaders.RETRY_AFTER.toLowerCase(Locale.ROOT),
            "x-request-id", "request-id"
    );

    private final ObjectMapper objectMapper;
    private final ParamOverrideEngine paramOverrideEngine;
    private final HeaderOverrideEngine headerOverrideEngine;
    private final AliImageRelayProperties properties;
    private final HttpClient httpClient;

    @Autowired
    public AliImageRelayClient(ObjectMapper objectMapper,
                               ParamOverrideEngine paramOverrideEngine,
                               HeaderOverrideEngine headerOverrideEngine,
                               AliImageRelayProperties properties) {
        this(objectMapper, paramOverrideEngine, headerOverrideEngine, properties,
                HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build());
    }

    AliImageRelayClient(ObjectMapper objectMapper,
                        ParamOverrideEngine paramOverrideEngine,
                        HeaderOverrideEngine headerOverrideEngine,
                        AliImageRelayProperties properties,
                        HttpClient httpClient) {
        this.objectMapper = objectMapper;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
        this.properties = properties;
        this.httpClient = httpClient;
    }

    public RelayHttpResponse invoke(ImageRelayContext imageRelayContext) {
        // Go 使用客户端原始模型判断同步协议，模型映射不改变端点类型。
        boolean syncModel = isSyncModel(imageRelayContext.getRequestModel());
        PreparedNativeImageRequest preparedRequest = prepareRequest(imageRelayContext, syncModel);
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(URI.create(preparedRequest.getUrl()))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + imageRelayContext.getUsingKey())
                .POST(HttpRequest.BodyPublishers.ofString(preparedRequest.getBody(), StandardCharsets.UTF_8));
        if (!syncModel) {
            requestBuilder.header("X-DashScope-Async", "enable");
        }
        headerOverrideEngine.apply(requestBuilder, preparedRequest.getOverrideHeaders());
        HttpResponse<String> upstreamResponse = execute(requestBuilder.build());
        if (upstreamResponse.statusCode() != 200) {
            return rawResponse(upstreamResponse);
        }
        JsonNode aliResponse = readAliResponse(upstreamResponse.body());
        if (!syncModel) {
            aliResponse = pollAsyncTask(imageRelayContext, aliResponse);
        }
        return normalizedResponse(upstreamResponse, aliResponse, imageRelayContext);
    }

    PreparedNativeImageRequest prepareRequest(ImageRelayContext imageRelayContext, boolean syncModel) {
        try {
            JsonNode rootNode = imageRelayContext.getValidatedRequest().getRootNode();
            if (rootNode == null || !rootNode.isObject()) {
                throw invalidInput();
            }
            ObjectNode requestBody = objectMapper.createObjectNode();
            requestBody.put("model", imageRelayContext.getUpstreamModel());
            JsonNode inputNode = rootNode.get("input");
            // 客户端显式 input 优先，便于透传 DashScope 原生多模态结构。
            requestBody.set("input", inputNode != null && !inputNode.isNull()
                    ? inputNode.deepCopy() : buildDefaultInput(imageRelayContext, syncModel));
            ObjectNode parametersNode = buildParameters(imageRelayContext, rootNode);
            if (!parametersNode.isEmpty()) {
                requestBody.set("parameters", parametersNode);
            }
            JsonNode responseFormatNode = rootNode.get("response_format");
            if (responseFormatNode != null && responseFormatNode.isTextual()
                    && !responseFormatNode.textValue().isBlank()) {
                requestBody.put("response_format", responseFormatNode.textValue());
            }

            RelayOverrideResult overrideResult = paramOverrideEngine.apply(imageRelayContext, requestBody);
            Map<String, String> overrideHeaders = headerOverrideEngine.resolve(
                    imageRelayContext.getSelectedChannel().getHeaderOverride(),
                    overrideResult.getRuntimeHeaders(), imageRelayContext.getRequestHeaders(),
                    imageRelayContext.getUsingKey(), false, overrideResult.isRuntimeHeadersFinal()
            );
            String baseUrl = requireBaseUrl(imageRelayContext);
            String url = baseUrl + (syncModel ? SYNC_IMAGE_PATH : ASYNC_IMAGE_PATH);
            URI.create(url);
            return new PreparedNativeImageRequest(
                    url, objectMapper.writeValueAsString(overrideResult.getRequestBody()), overrideHeaders);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw upstreamFailure(ErrorCode.SYSTEM_ERROR);
        }
    }

    private ObjectNode buildDefaultInput(ImageRelayContext imageRelayContext, boolean syncModel) {
        ObjectNode inputNode = objectMapper.createObjectNode();
        String prompt = imageRelayContext.getValidatedRequest().getRequest().getPrompt();
        if (!syncModel) {
            // 异步文生图只接收扁平 prompt。
            inputNode.put("prompt", prompt);
            return inputNode;
        }
        // 同步多模态模型要求 messages/content 结构。
        ArrayNode messagesNode = inputNode.putArray("messages");
        ObjectNode messageNode = messagesNode.addObject();
        messageNode.put("role", "user");
        messageNode.putArray("content").addObject().put("text", prompt);
        return inputNode;
    }

    private ObjectNode buildParameters(ImageRelayContext imageRelayContext, JsonNode rootNode) {
        JsonNode configuredParameters = rootNode.get("parameters");
        if (configuredParameters != null) {
            // 原生 parameters 存在时不再混入 OpenAI 顶层参数。
            if (configuredParameters.isNull()) {
                return objectMapper.createObjectNode();
            }
            if (!configuredParameters.isObject()) {
                throw invalidInput();
            }
            return (ObjectNode) configuredParameters.deepCopy();
        }
        ObjectNode parametersNode = objectMapper.createObjectNode();
        String size = imageRelayContext.getValidatedRequest().getRequest().getSize();
        if (size != null && !size.isBlank()) {
            // DashScope 尺寸分隔符使用星号。
            parametersNode.put("size", size.replace("x", "*"));
        }
        Integer imageCount = imageRelayContext.getValidatedRequest().getRequest().getN();
        if (imageCount != null) {
            parametersNode.put("n", imageCount);
        }
        JsonNode watermarkNode = rootNode.get("watermark");
        if (watermarkNode != null && watermarkNode.isBoolean()) {
            parametersNode.put("watermark", watermarkNode.booleanValue());
        }
        return parametersNode;
    }

    private JsonNode pollAsyncTask(ImageRelayContext imageRelayContext, JsonNode initialResponse) {
        String taskId = initialResponse.path("output").path("task_id").asText("");
        if (taskId.isBlank()) {
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
        // Go 首次查询前固定等待，避免任务尚未进入队列。
        sleep(properties.getInitialPollDelayMillis());
        RuntimeException lastFailure = null;
        int attempts = Math.max(properties.getMaxPollAttempts(), 1);
        for (int attempt = 0; attempt < attempts; attempt++) {
            JsonNode taskResponse;
            try {
                HttpRequest pollRequest = HttpRequest.newBuilder()
                        .uri(URI.create(requireBaseUrl(imageRelayContext) + "/api/v1/tasks/" + taskId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + imageRelayContext.getUsingKey())
                        .GET()
                        .build();
                HttpResponse<String> pollResponse = execute(pollRequest);
                taskResponse = parseAliResponse(pollResponse.body());
            } catch (RuntimeException exception) {
                // 网络或响应解析错误按 Go 规则重试到上限。
                lastFailure = exception;
                if (attempt + 1 < attempts) {
                    sleep(properties.getPollIntervalMillis());
                }
                continue;
            }
            if (!taskResponse.path("message").asText("").isBlank()) {
                // 已返回业务错误时继续轮询没有恢复价值。
                throw upstreamFailure(ErrorCode.BAD_GATEWAY);
            }
            String taskStatus = taskResponse.path("output").path("task_status").asText("");
            if ("SUCCEEDED".equals(taskStatus)) {
                return taskResponse;
            }
            // Go 在失败、取消、未知或空状态出现时立即结束轮询。
            if (taskStatus.isBlank() || Set.of("FAILED", "CANCELED", "UNKNOWN").contains(taskStatus)) {
                throw upstreamFailure(ErrorCode.BAD_GATEWAY);
            }
            if (attempt + 1 < attempts) {
                sleep(properties.getPollIntervalMillis());
            }
        }
        if (lastFailure != null) {
            throw lastFailure;
        }
        throw upstreamFailure(ErrorCode.BAD_GATEWAY);
    }

    private RelayHttpResponse normalizedResponse(HttpResponse<String> upstreamResponse,
                                                 JsonNode aliResponse,
                                                 ImageRelayContext imageRelayContext) {
        try {
            ObjectNode responseBody = objectMapper.createObjectNode();
            responseBody.put("created", Instant.now().getEpochSecond());
            // 统一输出 OpenAI data，同时保留 Ali 原始元数据。
            responseBody.set("data", buildImageData(aliResponse.path("output"), imageRelayContext));
            responseBody.set("metadata", aliResponse.deepCopy());
            HttpHeaders headers = filterResponseHeaders(upstreamResponse.headers().map());
            headers.setContentType(MediaType.APPLICATION_JSON);
            return new RelayHttpResponse(
                    HttpStatusCode.valueOf(200), headers, objectMapper.writeValueAsString(responseBody),
                    resolveRequestId(headers));
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
    }

    private ArrayNode buildImageData(JsonNode outputNode, ImageRelayContext imageRelayContext) {
        ArrayNode dataNode = objectMapper.createArrayNode();
        // b64_json 需要将临时图片 URL 转为内联内容。
        boolean base64Response = "b64_json".equalsIgnoreCase(rootValue(imageRelayContext, "response_format"));
        JsonNode resultsNode = outputNode.path("results");
        if (resultsNode.isArray() && !resultsNode.isEmpty()) {
            // 异步图片结果位于 results。
            resultsNode.forEach(result -> appendResult(dataNode, result, base64Response));
            return dataNode;
        }
        JsonNode choicesNode = outputNode.path("choices");
        if (choicesNode.isArray()) {
            // 同步多模态图片位于 choices.message.content。
            choicesNode.forEach(choice -> appendChoice(dataNode, choice, base64Response));
        }
        return dataNode;
    }

    private void appendResult(ArrayNode dataNode, JsonNode resultNode, boolean base64Response) {
        ObjectNode imageNode = dataNode.addObject();
        String url = resultNode.path("url").asText("");
        if (!url.isBlank()) {
            imageNode.put("url", url);
        }
        if (base64Response && !url.isBlank()) {
            // URL 响应按客户端格式要求转换为 Base64。
            imageNode.put("b64_json", downloadAsBase64(url));
        } else {
            String base64Image = resultNode.path("b64_image").asText("");
            if (!base64Image.isBlank()) {
                imageNode.put("b64_json", base64Image);
            }
        }
    }

    private void appendChoice(ArrayNode dataNode, JsonNode choiceNode, boolean base64Response) {
        ObjectNode imageNode = dataNode.addObject();
        JsonNode contentNode = choiceNode.path("message").path("content");
        if (!contentNode.isArray()) {
            return;
        }
        contentNode.forEach(content -> {
            String image = content.path("image").asText("");
            if (!image.isBlank()) {
                if (image.startsWith("http")) {
                    imageNode.put("url", image);
                    if (base64Response) {
                        imageNode.put("b64_json", downloadAsBase64(image));
                    }
                } else {
                    imageNode.put("b64_json", image);
                }
            }
            String text = content.path("text").asText("");
            if (!text.isBlank()) {
                imageNode.put("revised_prompt", text);
            }
        });
    }

    private JsonNode readAliResponse(String body) {
        JsonNode rootNode = parseAliResponse(body);
        // DashScope 顶层 message 表示提交阶段失败。
        if (!rootNode.path("message").asText("").isBlank()) {
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
        return rootNode;
    }

    private JsonNode parseAliResponse(String body) {
        try {
            JsonNode rootNode = objectMapper.readTree(body);
            if (rootNode == null || !rootNode.isObject()) {
                throw upstreamFailure(ErrorCode.BAD_GATEWAY);
            }
            return rootNode;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
    }

    private String downloadAsBase64(String imageUrl) {
        try {
            // 跟随重定向下载 DashScope 临时资源。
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

    private boolean isSyncModel(String model) {
        String modelName = model == null ? "" : model;
        List<String> patterns = properties.getSyncModelPatterns();
        if (patterns == null) {
            return false;
        }
        for (String pattern : patterns) {
            // Go 的 Contains 匹配区分大小写，此处保持一致。
            if (pattern != null && !pattern.isBlank() && modelName.contains(pattern)) {
                return true;
            }
        }
        return false;
    }

    private void sleep(long delayMillis) {
        if (delayMillis <= 0) {
            return;
        }
        try {
            Thread.sleep(delayMillis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw upstreamFailure(ErrorCode.BAD_GATEWAY);
        }
    }

    private String rootValue(ImageRelayContext imageRelayContext, String fieldName) {
        JsonNode valueNode = imageRelayContext.getValidatedRequest().getRootNode().get(fieldName);
        return valueNode != null && valueNode.isTextual() ? valueNode.textValue() : null;
    }

    private String requireBaseUrl(ImageRelayContext imageRelayContext) {
        String baseUrl = imageRelayContext.getSelectedChannel().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw upstreamFailure(ErrorCode.SYSTEM_ERROR);
        }
        String normalized = baseUrl.trim();
        // 固定路径拼接前清除多余尾斜杠。
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private RelayHttpResponse rawResponse(HttpResponse<String> upstreamResponse) {
        HttpHeaders headers = filterResponseHeaders(upstreamResponse.headers().map());
        return new RelayHttpResponse(HttpStatusCode.valueOf(upstreamResponse.statusCode()), headers,
                upstreamResponse.body(), resolveRequestId(headers));
    }

    private HttpHeaders filterResponseHeaders(Map<String, List<String>> upstreamHeaders) {
        HttpHeaders headers = new HttpHeaders();
        upstreamHeaders.forEach((name, values) -> {
            String normalizedName = name.toLowerCase(Locale.ROOT);
            // 仅转发协议头、请求 ID 与限流头。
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
            // 保留线程中断标记，交由统一退款链处理。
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
