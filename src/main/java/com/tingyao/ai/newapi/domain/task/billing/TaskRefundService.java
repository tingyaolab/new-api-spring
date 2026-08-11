package com.tingyao.ai.newapi.domain.task.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TaskRefundService {

    private static final Logger log = LoggerFactory.getLogger(TaskRefundService.class);
    private static final int LOG_TYPE_REFUND = 6;

    private final TaskFundingAdjustmentService taskFundingAdjustmentService;
    private final LogRepository logRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TaskRefundService(TaskFundingAdjustmentService taskFundingAdjustmentService,
                             LogRepository logRepository,
                             ObjectMapper objectMapper,
                             Clock clock) {
        this.taskFundingAdjustmentService = taskFundingAdjustmentService;
        this.logRepository = logRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /** 在终态 CAS 胜出后退还任务提交时预扣的额度。 */
    public void refundOnFailure(TaskEntity task, String reason) {
        if (task == null || task.getQuota() == null || task.getQuota() == 0) {
            return;
        }
        try {
            TaskPrivateData privateData = readPrivateData(task);
            refundFundingSource(task, privateData);
            recordRefundLog(task, privateData, reason);
            log.info("Task quota refunded, taskId={}, quota={}, billingSource={}",
                    task.getTaskId(), task.getQuota(), privateData.getBillingSource());
        } catch (RuntimeException exception) {
            // 资金调整失败后不重试，避免非幂等的钱包退款被重复执行。
            log.error("Task quota refund failed, taskId={}, quota={}, reason={}",
                    task.getTaskId(), task.getQuota(), exception.getMessage());
        }
    }

    private void refundFundingSource(TaskEntity task, TaskPrivateData privateData) {
        taskFundingAdjustmentService.adjust(task, privateData, -task.getQuota());
    }

    private Integer positiveTokenId(Integer tokenId) {
        return tokenId != null && tokenId > 0 ? tokenId : null;
    }

    private TaskPrivateData readPrivateData(TaskEntity task) {
        try {
            if (task.getPrivateData() == null || task.getPrivateData().isBlank()) {
                return new TaskPrivateData();
            }
            return objectMapper.readValue(task.getPrivateData(), TaskPrivateData.class);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Task private data is invalid", exception);
        }
    }

    private void recordRefundLog(TaskEntity task, TaskPrivateData privateData, String reason) {
        if (!logRepository.isPersistenceAvailable()) {
            return;
        }
        // 日志写入失败不应影响已完成的资金返还。
        LogEntity logEntity = new LogEntity();
        // 任务退款日志独立于原始提交消费日志，便于账单页追溯。
        logEntity.setUserId(task.getUserId());
        logEntity.setTokenId(positiveTokenId(privateData.getTokenId()));
        logEntity.setModelName(resolveModelName(privateData));
        logEntity.setChannelId(task.getChannelId());
        logEntity.setType(LOG_TYPE_REFUND);
        logEntity.setContent("Task quota refunded");
        logEntity.setQuota(task.getQuota());
        logEntity.setPromptTokens(0);
        logEntity.setCompletionTokens(0);
        logEntity.setUseTime(0);
        logEntity.setIsStream(false);
        logEntity.setLogGroup(task.getGroup());
        logEntity.setOther(writeLogOther(task, privateData, reason));
        logEntity.setCreatedAt(clock.instant().getEpochSecond());
        logRepository.insert(logEntity);
    }

    private String resolveModelName(TaskPrivateData privateData) {
        if (privateData.getBillingContext() == null) {
            return "";
        }
        return privateData.getBillingContext().getOriginModelName();
    }

    private String writeLogOther(TaskEntity task, TaskPrivateData privateData, String reason) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("task_id", task.getTaskId());
            other.put("reason", reason == null ? "" : reason);
            other.put("billing_source", privateData.getBillingSource());
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            return "{}";
        }
    }
}
