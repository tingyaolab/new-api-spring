package com.tingyao.ai.newapi.domain.task.adapter.sora;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskFetchRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Sora JSON 请求的校验、计费与状态解析边界。 */
@Component
public class SoraTaskAdapter implements TaskAdapter {

    private static final int MAX_DURATION_SECONDS = 3600;

    private final ObjectMapper objectMapper;

    public SoraTaskAdapter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String platform() { return String.valueOf(ChannelConstants.TYPE_SORA); }

    @Override
    public void validateRequestAndSetAction(TaskSubmitRequest request) {
        if (isMultipart(request)) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED, "Sora multipart request is not implemented");
        }
        JsonNode root = readRequest(request);
        String prompt = root.path("prompt").asText("").trim();
        String model = root.path("model").asText("").trim();
        if (prompt.isBlank() || model.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, prompt.isBlank() ? "Sora prompt is required" : "Sora model is required");
        }
        int seconds = seconds(root);
        if (seconds < 0 || seconds > MAX_DURATION_SECONDS) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Sora seconds must be between 1 and 3600");
        }
        validateSize(model, root.path("size").asText(""));
        if (!"remixGenerate".equals(request.getAction())) {
            request.setAction(hasImage(root) ? "generate" : "textGenerate");
        }
    }

    @Override
    public Map<String, Double> estimateBilling(TaskSubmitRequest request) {
        if (request != null && "remixGenerate".equals(request.getAction())) {
            return Map.of();
        }
        JsonNode root = readRequest(request);
        int seconds = seconds(root);
        String size = root.path("size").asText("");
        Map<String, Double> ratios = new LinkedHashMap<>();
        ratios.put("seconds", (double) (seconds <= 0 ? 4 : seconds));
        ratios.put("size", "1792x1024".equals(size) || "1024x1792".equals(size) ? 1.666667D : 1D);
        return ratios;
    }

    @Override
    public TaskInfo parseTaskResult(byte[] responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            TaskInfo info = new TaskInfo();
            String status = root.path("status").asText("");
            switch (status) {
                case "queued", "pending" -> info.setStatus(TaskStatus.QUEUED);
                case "processing", "in_progress" -> info.setStatus(TaskStatus.IN_PROGRESS);
                case "completed" -> info.setStatus(TaskStatus.SUCCESS);
                case "failed", "cancelled" -> {
                    info.setStatus(TaskStatus.FAILURE);
                    info.setFailReason(root.path("error").path("message").asText("task failed"));
                }
                default -> info.setStatus(TaskStatus.UNKNOWN);
            }
            int progress = root.path("progress").asInt(0);
            if (progress > 0 && progress < 100) { info.setProgress(progress + "%"); }
            info.setRawData(responseBody);
            return info;
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Sora task response is invalid");
        }
    }

    @Override
    public byte[] convertToOpenAiVideo(TaskEntity task) {
        try {
            ObjectNode root = (ObjectNode) objectMapper.readTree(task.getData());
            root.put("id", task.getTaskId());
            root.put("task_id", task.getTaskId());
            return objectMapper.writeValueAsBytes(root);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Sora task data is invalid");
        }
    }

    private JsonNode readRequest(TaskSubmitRequest request) {
        try {
            if (request == null || request.getBodyBytes() == null) { throw new IOException(); }
            JsonNode root = objectMapper.readTree(request.getBodyBytes());
            if (root == null || !root.isObject()) { throw new IOException(); }
            return root;
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Sora request is invalid");
        }
    }

    private boolean isMultipart(TaskSubmitRequest request) {
        if (request == null || request.getHeaders() == null) { return false; }
        return request.getHeaders().entrySet().stream().anyMatch(entry -> "content-type".equalsIgnoreCase(entry.getKey())
                && entry.getValue() != null && entry.getValue().toLowerCase().contains("multipart/form-data"));
    }

    private boolean hasImage(JsonNode root) {
        return !root.path("input_reference").asText("").isBlank() || !root.path("image").asText("").isBlank()
                || (root.path("images").isArray() && !root.path("images").isEmpty());
    }

    private int seconds(JsonNode root) {
        JsonNode seconds = root.has("seconds") ? root.get("seconds") : root.get("duration");
        if (seconds == null) { return 0; }
        try { return seconds.canConvertToInt() ? seconds.asInt() : Integer.parseInt(seconds.asText()); }
        catch (NumberFormatException exception) { return 0; }
    }

    private void validateSize(String model, String size) {
        if (!model.startsWith("sora-2") || size == null || size.isBlank()) { return; }
        boolean basicSize = "720x1280".equals(size) || "1280x720".equals(size);
        boolean proExtraSize = "1792x1024".equals(size) || "1024x1792".equals(size);
        if (!basicSize && !("sora-2-pro".equals(model) && proExtraSize)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Sora size is invalid");
        }
    }
}
