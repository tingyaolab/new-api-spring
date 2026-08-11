package com.tingyao.ai.newapi.domain.task.adapter.gemini;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ChannelUpstreamException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.adapter.OpenAiVideoConverterSupport;
import com.tingyao.ai.newapi.domain.task.model.TaskFetchRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.model.TaskUpstreamContext;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

@Component
public class GeminiVeoTaskAdapter implements TaskAdapter {

    private static final String DEFAULT_API_VERSION = "v1beta";
    private static final int DEFAULT_DURATION_SECONDS = 8;
    private static final int MAX_DURATION_SECONDS = 3600;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final VeoMultipartRequestParser veoMultipartRequestParser;

    @Autowired
    public GeminiVeoTaskAdapter(ObjectMapper objectMapper, VeoMultipartRequestParser veoMultipartRequestParser) {
        this(objectMapper, HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build(), veoMultipartRequestParser);
    }

    GeminiVeoTaskAdapter(ObjectMapper objectMapper, HttpClient httpClient, VeoMultipartRequestParser veoMultipartRequestParser) {
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
        this.veoMultipartRequestParser = veoMultipartRequestParser;
    }

    @Override
    public String platform() {
        return String.valueOf(ChannelConstants.TYPE_GEMINI);
    }

    @Override
    public void validateRequestAndSetAction(TaskSubmitRequest request) {
        // 校验与实际转换共用解析规则。
        parseRequest(request);
    }

    @Override
    public Map<String, Double> estimateBilling(TaskSubmitRequest request) {
        // 时长和分辨率倍率必须在预扣费前确定。
        GeminiVeoRequest veoRequest = parseRequest(request);
        Map<String, Double> ratios = new LinkedHashMap<>();
        ratios.put("seconds", (double) resolveDuration(veoRequest));
        ratios.put("resolution", resolveResolutionRatio(veoRequest.getModel(), resolveResolution(veoRequest)));
        return ratios;
    }

    @Override
    public TaskSubmitResult submit(TaskSubmitRequest request, TaskUpstreamContext upstreamContext) {
        // 请求转换与上游调用都以本次渠道快照为准。
        GeminiVeoRequest veoRequest = parseRequest(request);
        validateUpstreamContext(upstreamContext);
        byte[] requestBody = buildRequestBody(veoRequest);
        HttpRequest upstreamRequest = HttpRequest.newBuilder()
                .uri(URI.create(buildSubmitUrl(upstreamContext)))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header("x-goog-api-key", upstreamContext.getApiKey().trim())
                .POST(HttpRequest.BodyPublishers.ofByteArray(requestBody))
                .build();
        HttpResponse<byte[]> response = execute(upstreamRequest);
        if (response.statusCode() != 200) {
            throw new ChannelUpstreamException(response.statusCode(), "bad_response_status_code", false,
                    "Gemini Veo upstream returned an invalid response");
        }
        String operationName = readOperationName(response.body());
        TaskSubmitResult result = new TaskSubmitResult();
        result.setPlatform(platform());
        // operation name 不可作为公开任务 ID 返回。
        result.setUpstreamTaskId(Base64.getUrlEncoder().withoutPadding()
                .encodeToString(operationName.getBytes(StandardCharsets.UTF_8)));
        result.setTaskData(response.body());
        return result;
    }

    @Override
    public byte[] fetchTask(TaskFetchRequest request) {
        validateFetchRequest(request);
        HttpRequest upstreamRequest = HttpRequest.newBuilder()
                .uri(URI.create(buildFetchUrl(request)))
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .header("x-goog-api-key", request.getKey().trim())
                .GET()
                .build();
        HttpResponse<byte[]> response = execute(upstreamRequest);
        if (response.statusCode() != 200) {
            throw new ChannelUpstreamException(response.statusCode(), "bad_response_status_code", false,
                    "Gemini Veo task query returned an invalid response");
        }
        return response.body();
    }

    @Override
    public TaskInfo parseTaskResult(byte[] responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            if (root == null || !root.isObject()) {
                throw new IOException("response is not an object");
            }
            TaskInfo taskInfo = new TaskInfo();
            String errorMessage = root.path("error").path("message").asText("").trim();
            if (!errorMessage.isEmpty()) {
                taskInfo.setStatus(TaskStatus.FAILURE);
                taskInfo.setProgress("100%");
                taskInfo.setFailReason(errorMessage);
            } else if (!root.path("done").asBoolean(false)) {
                taskInfo.setStatus(TaskStatus.IN_PROGRESS);
                taskInfo.setProgress("50%");
            } else {
                taskInfo.setStatus(TaskStatus.SUCCESS);
                taskInfo.setProgress("100%");
                String resultUrl = root.at("/response/generateVideoResponse/generatedVideos/0/video/uri").asText("").trim();
                if (!resultUrl.isEmpty()) {
                    taskInfo.setResultUrl(resultUrl);
                }
            }
            taskInfo.setRawData(responseBody);
            return taskInfo;
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini Veo task response is invalid");
        }
    }

    @Override
    public byte[] convertToOpenAiVideo(TaskEntity task) {
        try {
            return OpenAiVideoConverterSupport.writeVideo(objectMapper, task, resolveCompletedAt(task), Map.of());
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini Veo task data is invalid");
        }
    }

    String buildSubmitUrl(TaskUpstreamContext upstreamContext) {
        // 版本由任务上下文提供，未配置时使用 Go 的默认 v1beta。
        String baseUrl = trimTrailingSlash(upstreamContext.getBaseUrl());
        String version = isBlank(upstreamContext.getApiVersion())
                ? DEFAULT_API_VERSION : upstreamContext.getApiVersion().trim();
        return baseUrl + "/" + version + "/models/" + upstreamContext.getUpstreamModelName().trim()
                + ":predictLongRunning";
    }

    String buildFetchUrl(TaskFetchRequest request) {
        String upstreamTaskId = String.valueOf(request.getBody().get("task_id"));
        String operationName;
        try {
            operationName = new String(Base64.getUrlDecoder().decode(upstreamTaskId), StandardCharsets.UTF_8).trim();
        } catch (IllegalArgumentException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini Veo upstream task ID is invalid");
        }
        String version = DEFAULT_API_VERSION;
        return trimTrailingSlash(request.getBaseUrl()) + "/" + version + "/" + operationName;
    }

    /** 将 OpenAI 兼容请求转换为 Gemini 与 Vertex 共用的 Veo 载荷。 */
    public JsonNode buildVeoRequestPayload(TaskSubmitRequest request) {
        try {
            return objectMapper.readTree(buildRequestBody(parseRequest(request)));
        } catch (IOException exception) {
            throw new IllegalStateException("Gemini Veo request parsing failed", exception);
        }
    }

    private byte[] buildRequestBody(GeminiVeoRequest request) {
        // Go 侧只将第一个图片输入映射到 Veo instance.image。
        ObjectNode payload = objectMapper.createObjectNode();
        ArrayNode instances = payload.putArray("instances");
        ObjectNode instance = instances.addObject();
        instance.put("prompt", request.getPrompt());
        VeoImageInput image = parseImage(request.firstImage());
        if (image != null) {
            ObjectNode imageNode = instance.putObject("image");
            imageNode.put("bytesBase64Encoded", image.base64Content());
            imageNode.put("mimeType", image.mimeType());
        }

        ObjectNode parameters = payload.putObject("parameters");
        // 元数据只允许覆盖 Veo 已知参数，避免注入无关上游字段。
        copySupportedMetadata(request.getMetadata(), parameters);
        if (!parameters.has("durationSeconds") && request.getDuration() > 0) {
            parameters.put("durationSeconds", request.getDuration());
        }
        if (!parameters.has("resolution") && !isBlank(request.getSize())) {
            parameters.put("resolution", sizeToResolution(request.getSize()));
        }
        if (!parameters.has("aspectRatio") && !isBlank(request.getSize())) {
            parameters.put("aspectRatio", sizeToAspectRatio(request.getSize()));
        }
        parameters.put("sampleCount", 1);
        try {
            return objectMapper.writeValueAsBytes(payload);
        } catch (IOException exception) {
            throw new IllegalStateException("Gemini Veo request serialization failed", exception);
        }
    }

    private GeminiVeoRequest parseRequest(TaskSubmitRequest request) {
        if (request == null || request.getBodyBytes() == null || request.getBodyBytes().length == 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini Veo request body is required");
        }
        try {
            JsonNode root = isMultipart(request) ? veoMultipartRequestParser.parse(request) : objectMapper.readTree(request.getBodyBytes());
            if (root == null || !root.isObject()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini Veo request must be a JSON object");
            }
            GeminiVeoRequest veoRequest = GeminiVeoRequest.from(root);
            if (isBlank(veoRequest.getPrompt())) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini Veo prompt is required");
            }
            int duration = veoRequest.getDuration();
            // 零值由 Veo 默认时长处理，负值和超限值必须拒绝。
            if (duration < 0 || duration > MAX_DURATION_SECONDS) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini Veo seconds must be between 1 and 3600");
            }
            return veoRequest;
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini Veo request is invalid");
        }
    }

    private void validateUpstreamContext(TaskUpstreamContext upstreamContext) {
        // 凭据只能来自渠道运行时快照，不能来自客户端请求头。
        if (upstreamContext == null || isBlank(upstreamContext.getBaseUrl()) || isBlank(upstreamContext.getApiKey())
                || isBlank(upstreamContext.getUpstreamModelName())) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Gemini Veo upstream context is incomplete");
        }
    }

    private void validateFetchRequest(TaskFetchRequest request) {
        if (request == null || isBlank(request.getBaseUrl()) || isBlank(request.getKey())
                || request.getBody() == null || !(request.getBody().get("task_id") instanceof String taskId)
                || taskId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Gemini Veo task query is incomplete");
        }
    }

    private HttpResponse<byte[]> execute(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ChannelUpstreamException(null, "upstream_request_interrupted", false,
                    "Gemini Veo upstream request was interrupted", exception);
        } catch (IOException exception) {
            throw new ChannelUpstreamException(null, "upstream_request_failed", false,
                    "Gemini Veo upstream request failed", exception);
        }
    }

    private String readOperationName(byte[] responseBody) {
        // Gemini 成功响应必须包含可供后续轮询的 operation name。
        try {
            String operationName = objectMapper.readTree(responseBody).path("name").asText();
            if (isBlank(operationName)) {
                throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini Veo upstream operation name is missing");
            }
            return operationName.trim();
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini Veo upstream response is invalid");
        }
    }

    private int resolveDuration(GeminiVeoRequest request) {
        // 时长优先级与 Go ResolveVeoDuration 保持一致。
        JsonNode metadataDuration = request.getMetadata().get("durationSeconds");
        int duration = positiveInt(metadataDuration);
        if (duration == 0) {
            duration = request.getDuration();
        }
        return duration > 0 ? Math.min(duration, MAX_DURATION_SECONDS) : DEFAULT_DURATION_SECONDS;
    }

    private String resolveResolution(GeminiVeoRequest request) {
        JsonNode metadataResolution = request.getMetadata().get("resolution");
        if (metadataResolution != null && metadataResolution.isTextual() && !metadataResolution.asText().isBlank()) {
            return metadataResolution.asText().trim().toLowerCase();
        }
        return isBlank(request.getSize()) ? "720p" : sizeToResolution(request.getSize());
    }

    private double resolveResolutionRatio(String modelName, String resolution) {
        // 只有 4K 使用 Veo 3.1 的差异定价倍率。
        if (!"4k".equals(resolution)) {
            return 1D;
        }
        String normalizedModelName = modelName == null ? "" : modelName;
        if (normalizedModelName.contains("3.1-fast-generate")) {
            return 2.333333D;
        }
        return normalizedModelName.contains("3.1-generate") || normalizedModelName.contains("3.1") ? 1.5D : 1D;
    }

    private void copySupportedMetadata(Map<String, JsonNode> metadata, ObjectNode parameters) {
        String[] supportedFields = {"durationSeconds", "resolution", "aspectRatio", "negativePrompt", "personGeneration",
                "storageUri", "compressionQuality", "resizeMode", "seed", "generateAudio"};
        for (String field : supportedFields) {
            JsonNode value = metadata.get(field);
            if (value != null && !value.isNull()) {
                parameters.set(field, value);
            }
        }
    }

    private VeoImageInput parseImage(String image) {
        // Go 当前没有实现远程 URL 下载，不能将 URL 直接透传给 Veo。
        if (isBlank(image) || image.trim().startsWith("http://") || image.trim().startsWith("https://")) {
            return null;
        }
        String content = image.trim();
        if (content.startsWith("data:")) {
            int separator = content.indexOf(',');
            if (separator < 0 || separator == content.length() - 1) {
                return null;
            }
            String metadata = content.substring(5, separator);
            String mimeType = metadata.split(";", 2)[0];
            return new VeoImageInput(content.substring(separator + 1),
                    isBlank(mimeType) ? "application/octet-stream" : mimeType);
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(content);
            return new VeoImageInput(content, detectImageMimeType(bytes));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private String detectImageMimeType(byte[] bytes) {
        // 保留 PNG、JPEG 两类常见图像的稳定识别结果。
        if (bytes.length >= 8 && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return "image/png";
        }
        if (bytes.length >= 3 && bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xD8 && bytes[2] == (byte) 0xFF) {
            return "image/jpeg";
        }
        return "application/octet-stream";
    }

    private String sizeToResolution(String size) {
        // 无法识别尺寸时回退到 Go 的 720p 默认值。
        int[] dimensions = parseSize(size);
        if (dimensions == null) {
            return "720p";
        }
        int maxDimension = Math.max(dimensions[0], dimensions[1]);
        if (maxDimension >= 3840) {
            return "4k";
        }
        return maxDimension >= 1920 ? "1080p" : "720p";
    }

    private String sizeToAspectRatio(String size) {
        int[] dimensions = parseSize(size);
        return dimensions != null && dimensions[1] > dimensions[0] ? "9:16" : "16:9";
    }

    private int[] parseSize(String size) {
        if (isBlank(size)) {
            return null;
        }
        String[] parts = size.trim().toLowerCase().split("x", 2);
        if (parts.length != 2) {
            return null;
        }
        try {
            int width = Integer.parseInt(parts[0]);
            int height = Integer.parseInt(parts[1]);
            return width > 0 && height > 0 ? new int[]{width, height} : null;
        } catch (NumberFormatException exception) {
            // 非法尺寸交由默认分辨率兜底。
            return null;
        }
    }

    private int positiveInt(JsonNode value) {
        if (value == null) {
            return 0;
        }
        if (value.canConvertToInt()) {
            return Math.max(0, value.asInt());
        }
        if (value.isTextual()) {
            try {
                return Math.max(0, Integer.parseInt(value.asText()));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private String trimTrailingSlash(String value) {
        String trimmed = value.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private boolean isMultipart(TaskSubmitRequest request) {
        return request != null && request.getHeaders().entrySet().stream().anyMatch(entry ->
                "content-type".equalsIgnoreCase(entry.getKey()) && entry.getValue() != null
                        && entry.getValue().toLowerCase().contains("multipart/form-data"));
    }

    private long resolveCompletedAt(TaskEntity task) {
        if (task.getFinishTime() != null && task.getFinishTime() > 0) {
            return task.getFinishTime();
        }
        return task.getUpdatedAt() == null ? 0L : task.getUpdatedAt();
    }

    private static class GeminiVeoRequest {

        private final String prompt;
        private final String model;
        private final String size;
        private final int duration;
        private final String firstImage;
        private final Map<String, JsonNode> metadata;

        private GeminiVeoRequest(String prompt, String model, String size, int duration,
                                 String firstImage, Map<String, JsonNode> metadata) {
            this.prompt = prompt;
            this.model = model;
            this.size = size;
            this.duration = duration;
            this.firstImage = firstImage;
            this.metadata = metadata;
        }

        private static GeminiVeoRequest from(JsonNode root) {
            // 保留原始 metadata 节点，后续只读取 Veo 白名单字段。
            Map<String, JsonNode> metadata = new LinkedHashMap<>();
            JsonNode metadataNode = root.path("metadata");
            if (metadataNode.isObject()) {
                metadataNode.fields().forEachRemaining(entry -> metadata.put(entry.getKey(), entry.getValue()));
            }
            String image = text(root, "image");
            String firstImage = image;
            JsonNode images = root.path("images");
            if (images.isArray() && !images.isEmpty() && images.get(0).isTextual()) {
                firstImage = images.get(0).asText();
            }
            return new GeminiVeoRequest(text(root, "prompt"), text(root, "model"), text(root, "size"),
                    number(root.get("duration"), text(root, "seconds")), firstImage, metadata);
        }

        private static String text(JsonNode root, String field) {
            JsonNode value = root.get(field);
            return value != null && value.isTextual() ? value.asText().trim() : "";
        }

        private static int number(JsonNode value, String fallback) {
            if (value != null && value.canConvertToInt()) {
                return value.asInt();
            }
            try {
                return fallback.isBlank() ? 0 : Integer.parseInt(fallback);
            } catch (NumberFormatException exception) {
                return 0;
            }
        }

        private String getPrompt() { return prompt; }
        private String getModel() { return model; }
        private String getSize() { return size; }
        private int getDuration() { return duration; }
        private String firstImage() { return firstImage; }
        private Map<String, JsonNode> getMetadata() { return metadata; }
    }

    private static class VeoImageInput {

        private final String base64Content;
        private final String mimeType;

        private VeoImageInput(String base64Content, String mimeType) {
            this.base64Content = base64Content;
            this.mimeType = mimeType;
        }

        private String base64Content() {
            return base64Content;
        }

        private String mimeType() {
            return mimeType;
        }
    }
}
