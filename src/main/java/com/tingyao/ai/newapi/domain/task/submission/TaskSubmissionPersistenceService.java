package com.tingyao.ai.newapi.domain.task.submission;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.task.TaskIdGenerator;
import com.tingyao.ai.newapi.domain.task.TaskStatus;
import com.tingyao.ai.newapi.domain.task.model.TaskBillingContext;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.submission.model.TaskSubmissionContext;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TaskSubmissionPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(TaskSubmissionPersistenceService.class);
    private static final String DEFAULT_NODE_NAME = "spring-node";

    private final TaskRepository taskRepository;
    private final ObjectMapper objectMapper;
    private final NewApiProperties newApiProperties;
    private final Clock clock;

    public TaskSubmissionPersistenceService(TaskRepository taskRepository,
                                            ObjectMapper objectMapper,
                                            NewApiProperties newApiProperties,
                                            Clock clock) {
        this.taskRepository = taskRepository;
        this.objectMapper = objectMapper;
        this.newApiProperties = newApiProperties;
        this.clock = clock;
    }

    /** 将上游已受理的任务转换为可轮询、可结算的本地记录。 */
    public TaskEntity persist(TaskSubmissionContext context, TaskSubmitResult submitResult) {
        validate(context, submitResult);
        long timestamp = clock.instant().getEpochSecond();
        TaskEntity task = new TaskEntity();
        task.setCreatedAt(timestamp);
        task.setUpdatedAt(timestamp);
        task.setTaskId(resolvePublicTaskId(submitResult));
        task.setPlatform(resolvePlatform(context, submitResult));
        task.setUserId(context.getUserId());
        task.setGroup(context.getGroup());
        task.setChannelId(context.getChannelId());
        task.setQuota(submitResult.getQuota());
        task.setAction(context.getAction());
        task.setStatus(TaskStatus.NOT_START.name());
        task.setSubmitTime(timestamp);
        task.setStartTime(0L);
        task.setFinishTime(0L);
        task.setProgress("0%");
        task.setProperties(writeJson(buildProperties(context)));
        task.setPrivateData(writeJson(buildPrivateData(context, submitResult)));
        task.setData(readTaskData(submitResult));
        taskRepository.insert(task);
        log.info("Task submission persisted, taskId={}, channelId={}, platform={}",
                task.getTaskId(), task.getChannelId(), task.getPlatform());
        return task;
    }

    private void validate(TaskSubmissionContext context, TaskSubmitResult submitResult) {
        if (context == null || submitResult == null) {
            throw new IllegalArgumentException("Task submission context and result are required");
        }
        if (context.getUserId() == null || context.getChannelId() == null) {
            throw new IllegalArgumentException("Task owner and channel are required");
        }
        if (isBlank(context.getAction())) {
            throw new IllegalArgumentException("Task action is required");
        }
        if (isBlank(context.getPlatform()) && isBlank(submitResult.getPlatform())) {
            throw new IllegalArgumentException("Task platform is required");
        }
        if (submitResult.getQuota() < 0) {
            throw new IllegalArgumentException("Task quota must not be negative");
        }
    }

    private String resolvePublicTaskId(TaskSubmitResult submitResult) {
        if (!isBlank(submitResult.getPublicTaskId())) {
            return submitResult.getPublicTaskId().trim();
        }
        return TaskIdGenerator.generate();
    }

    private String resolvePlatform(TaskSubmissionContext context, TaskSubmitResult submitResult) {
        if (!isBlank(submitResult.getPlatform())) {
            return submitResult.getPlatform().trim();
        }
        return context.getPlatform().trim();
    }

    private Map<String, String> buildProperties(TaskSubmissionContext context) {
        Map<String, String> properties = new LinkedHashMap<>();
        addIfPresent(properties, "origin_model_name", context.getOriginModelName());
        addIfPresent(properties, "upstream_model_name", context.getUpstreamModelName());
        return properties;
    }

    private TaskPrivateData buildPrivateData(TaskSubmissionContext context, TaskSubmitResult submitResult) {
        TaskPrivateData privateData = new TaskPrivateData();
        privateData.setUpstreamTaskId(trimToNull(submitResult.getUpstreamTaskId()));
        privateData.setBillingSource(trimToNull(context.getBillingSource()));
        privateData.setSubscriptionId(context.getSubscriptionId());
        privateData.setTokenId(context.getTokenId());
        privateData.setNodeName(resolveNodeName());
        privateData.setBillingContext(buildBillingContext(context));
        if (requiresPersistedKey(context.getChannelType())) {
            privateData.setKey(trimToNull(context.getChannelKey()));
        }
        return privateData;
    }

    // 仅 Gemini 与 Vertex 查询时会使用提交时的密钥。
    private boolean requiresPersistedKey(Integer channelType) {
        return channelType != null
                && (channelType == ChannelConstants.TYPE_GEMINI || channelType == ChannelConstants.TYPE_VERTEX_AI);
    }

    private TaskBillingContext buildBillingContext(TaskSubmissionContext context) {
        TaskBillingContext billingContext = new TaskBillingContext();
        if (context.getBillingSnapshot() != null) {
            billingContext.setModelPrice(toDouble(context.getBillingSnapshot().getModelPrice()));
            billingContext.setGroupRatio(toDouble(context.getBillingSnapshot().getGroupRatio()));
            billingContext.setModelRatio(toDouble(context.getBillingSnapshot().getModelRatio()));
            billingContext.setPerCallBilling(context.getBillingSnapshot().isUsePrice());
        }
        billingContext.setOriginModelName(trimToNull(context.getOriginModelName()));
        billingContext.setOtherRatios(new LinkedHashMap<>(context.getOtherRatios()));
        return billingContext;
    }

    private String resolveNodeName() {
        String nodeName = newApiProperties.getSystemTask().getNodeName();
        return isBlank(nodeName) ? DEFAULT_NODE_NAME : nodeName.trim();
    }

    private String readTaskData(TaskSubmitResult submitResult) {
        if (submitResult.getTaskData() == null || submitResult.getTaskData().length == 0) {
            return null;
        }
        return new String(submitResult.getTaskData(), StandardCharsets.UTF_8);
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Task submission data serialization failed", exception);
        }
    }

    private void addIfPresent(Map<String, String> values, String name, String value) {
        String normalizedValue = trimToNull(value);
        if (normalizedValue != null) {
            values.put(name, normalizedValue);
        }
    }

    private Double toDouble(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }
}
