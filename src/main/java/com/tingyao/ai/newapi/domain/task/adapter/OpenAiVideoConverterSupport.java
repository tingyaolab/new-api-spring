package com.tingyao.ai.newapi.domain.task.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OpenAiVideoConverterSupport {

    private static final Pattern MODEL_PATTERN = Pattern.compile("models/([^/]+)/operations/");
    private static final String DEFAULT_MODEL_NAME = "veo-3.0-generate-001";

    private OpenAiVideoConverterSupport() {
    }

    public static byte[] writeVideo(ObjectMapper objectMapper, TaskEntity task, long completedAt,
                                    Map<String, ?> metadata) {
        try {
            ObjectNode response = objectMapper.createObjectNode();
            response.put("id", task.getTaskId());
            response.put("object", "video");
            response.put("model", resolveModelName(objectMapper, task));
            response.put("status", resolveStatus(task.getStatus()));
            response.put("progress", parseProgress(task.getProgress()));
            response.put("created_at", positiveLong(task.getCreatedAt()));
            if (completedAt > 0) {
                response.put("completed_at", completedAt);
            }
            if (metadata != null && !metadata.isEmpty()) {
                response.set("metadata", objectMapper.valueToTree(metadata));
            }
            return objectMapper.writeValueAsBytes(response);
        } catch (Exception exception) {
            throw new IllegalArgumentException("OpenAI video response cannot be serialized", exception);
        }
    }

    public static String resolveModelName(ObjectMapper objectMapper, TaskEntity task) {
        // Go 优先从上游 operation name 反推出实际模型名。
        String operationName = decodeUpstreamOperationName(objectMapper, task);
        String modelName = extractModelFromOperationName(operationName);
        return modelName.isBlank() ? DEFAULT_MODEL_NAME : modelName;
    }

    private static String decodeUpstreamOperationName(ObjectMapper objectMapper, TaskEntity task) {
        String upstreamTaskId = resolveUpstreamTaskId(objectMapper, task);
        if (upstreamTaskId.isBlank()) {
            return "";
        }
        try {
            return new String(Base64.getUrlDecoder().decode(upstreamTaskId), StandardCharsets.UTF_8).trim();
        } catch (IllegalArgumentException exception) {
            return "";
        }
    }

    private static String resolveUpstreamTaskId(ObjectMapper objectMapper, TaskEntity task) {
        if (task == null) {
            return "";
        }
        String upstreamTaskId = readPrivateDataField(objectMapper, task.getPrivateData(), "upstream_task_id");
        if (!upstreamTaskId.isBlank()) {
            return upstreamTaskId;
        }
        return task.getTaskId() == null ? "" : task.getTaskId().trim();
    }

    private static String readPrivateDataField(ObjectMapper objectMapper, String privateData, String field) {
        if (privateData == null || privateData.isBlank()) {
            return "";
        }
        try {
            JsonNode root = objectMapper.readTree(privateData);
            return root.path(field).asText("").trim();
        } catch (Exception exception) {
            return "";
        }
    }

    private static String extractModelFromOperationName(String operationName) {
        if (operationName == null || operationName.isBlank()) {
            return "";
        }
        Matcher matcher = MODEL_PATTERN.matcher(operationName);
        if (matcher.find()) {
            return matcher.group(1);
        }
        int modelStart = operationName.indexOf("models/");
        if (modelStart < 0) {
            return "";
        }
        String tail = operationName.substring(modelStart + "models/".length());
        int operationStart = tail.indexOf("/operations/");
        return operationStart > 0 ? tail.substring(0, operationStart) : "";
    }

    private static String resolveStatus(String status) {
        try {
            return TaskStatus.valueOf(status).toOpenAiVideoStatus();
        } catch (Exception exception) {
            return "unknown";
        }
    }

    private static int parseProgress(String progress) {
        if (progress == null || progress.isBlank()) {
            return 0;
        }
        try {
            return Integer.parseInt(progress.trim().replace("%", ""));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    private static long positiveLong(Long value) {
        return value == null || value < 0 ? 0L : value;
    }
}
