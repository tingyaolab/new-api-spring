package com.tingyao.ai.newapi.domain.task.origin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.task.model.TaskBillingContext;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 复现 Go ResolveOriginTask 的本地原任务校验与上下文提取。 */
@Service
public class TaskOriginResolver {

    private static final int MAX_TASK_DURATION_SECONDS = 3600;

    private final TaskRepository taskRepository;
    private final ChannelRepository channelRepository;
    private final ObjectMapper objectMapper;

    public TaskOriginResolver(TaskRepository taskRepository, ChannelRepository channelRepository, ObjectMapper objectMapper) {
        this.taskRepository = taskRepository;
        this.channelRepository = channelRepository;
        this.objectMapper = objectMapper;
    }

    /** 仅按当前用户读取原任务，禁止 remix 跨用户引用任务资源。 */
    public TaskOriginResolution resolve(TokenContext tokenContext, String originTaskId) {
        Integer userId = tokenContext == null ? null : tokenContext.getUserId();
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
        if (originTaskId == null || originTaskId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "origin task ID is required");
        }
        ensurePersistenceAvailable();
        TaskEntity originTask = taskRepository.findByTaskId(userId, originTaskId.trim())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "Origin task does not exist"));
        ChannelEntity channel = loadEnabledOriginChannel(originTask);
        return new TaskOriginResolution(originTask, channel, resolveOriginModelName(originTask),
                resolveOriginBillingRatios(originTask));
    }

    private void ensurePersistenceAvailable() {
        if (!taskRepository.isPersistenceAvailable() || !channelRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Task origin persistence is not available");
        }
    }

    private ChannelEntity loadEnabledOriginChannel(TaskEntity originTask) {
        if (originTask.getChannelId() == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Origin task channel is missing");
        }
        ChannelEntity channel = channelRepository.findById(originTask.getChannelId())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "Origin task channel is not available"));
        if (!Integer.valueOf(ChannelConstants.STATUS_ENABLED).equals(channel.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Origin task channel is disabled");
        }
        return channel;
    }

    private String resolveOriginModelName(TaskEntity originTask) {
        JsonNode properties = readJson(originTask.getProperties());
        String modelName = text(properties, "origin_model_name");
        if (modelName.isBlank()) {
            modelName = text(properties, "upstream_model_name");
        }
        if (modelName.isBlank()) {
            modelName = text(readJson(originTask.getData()), "model");
        }
        if (modelName.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Origin task model is missing");
        }
        return modelName;
    }

    private Map<String, Double> resolveOriginBillingRatios(TaskEntity originTask) {
        TaskPrivateData privateData = readPrivateData(originTask);
        TaskBillingContext billingContext = privateData.getBillingContext();
        if (billingContext != null && billingContext.getOtherRatios() != null && !billingContext.getOtherRatios().isEmpty()) {
            return new LinkedHashMap<>(billingContext.getOtherRatios());
        }
        return resolveLegacyBillingRatios(readJson(originTask.getData()));
    }

    private Map<String, Double> resolveLegacyBillingRatios(JsonNode taskData) {
        int seconds = positiveInt(taskData == null ? null : taskData.get("seconds"));
        seconds = seconds == 0 ? 4 : Math.min(seconds, MAX_TASK_DURATION_SECONDS);
        String size = text(taskData, "size");
        Map<String, Double> ratios = new LinkedHashMap<>();
        ratios.put("seconds", (double) seconds);
        ratios.put("size", "1792x1024".equals(size) || "1024x1792".equals(size) ? 1.666667D : 1D);
        return ratios;
    }

    private TaskPrivateData readPrivateData(TaskEntity task) {
        try {
            return task.getPrivateData() == null || task.getPrivateData().isBlank()
                    ? new TaskPrivateData() : objectMapper.readValue(task.getPrivateData(), TaskPrivateData.class);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Origin task private data is invalid");
        }
    }

    private JsonNode readJson(String value) {
        try {
            return value == null || value.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(value);
        } catch (Exception exception) {
            return objectMapper.createObjectNode();
        }
    }

    private String text(JsonNode node, String field) {
        return node == null ? "" : node.path(field).asText("").trim();
    }

    private int positiveInt(JsonNode node) {
        if (node == null) {
            return 0;
        }
        if (node.canConvertToInt()) {
            return Math.max(0, node.asInt());
        }
        try {
            return Math.max(0, Integer.parseInt(node.asText()));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }
}
