package com.tingyao.ai.newapi.domain.task.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.billing.model.BillingRatioSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.QuotaCalculationResult;
import com.tingyao.ai.newapi.domain.billing.model.QuotaClamp;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskAdapterRegistry;
import com.tingyao.ai.newapi.domain.task.model.TaskBillingContext;
import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.domain.usage.UsageAccountingWriteService;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TaskSuccessSettlementService {

    private static final Logger log = LoggerFactory.getLogger(TaskSuccessSettlementService.class);
    private static final int LOG_TYPE_CONSUME = 2;
    private static final int LOG_TYPE_REFUND = 6;

    private final TaskAdapterRegistry taskAdapterRegistry;
    private final TaskFundingAdjustmentService taskFundingAdjustmentService;
    private final BillingRatioService billingRatioService;
    private final BillingQuotaCalculator billingQuotaCalculator;
    private final TaskRepository taskRepository;
    private final UsageAccountingWriteService usageAccountingWriteService;
    private final LogRepository logRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TaskSuccessSettlementService(TaskAdapterRegistry taskAdapterRegistry,
                                        TaskFundingAdjustmentService taskFundingAdjustmentService,
                                        BillingRatioService billingRatioService,
                                        BillingQuotaCalculator billingQuotaCalculator,
                                        TaskRepository taskRepository,
                                        UsageAccountingWriteService usageAccountingWriteService,
                                        LogRepository logRepository,
                                        ObjectMapper objectMapper,
                                        Clock clock) {
        this.taskAdapterRegistry = taskAdapterRegistry;
        this.taskFundingAdjustmentService = taskFundingAdjustmentService;
        this.billingRatioService = billingRatioService;
        this.billingQuotaCalculator = billingQuotaCalculator;
        this.taskRepository = taskRepository;
        this.usageAccountingWriteService = usageAccountingWriteService;
        this.logRepository = logRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /** 成功状态已由调用方 CAS 固化，此处只处理一次差额资金调整。 */
    public void settleOnSuccess(TaskEntity task, TaskInfo taskInfo) {
        try {
            TaskPrivateData privateData = readPrivateData(task);
            QuotaCalculationResult calculation = resolveActualQuota(task, taskInfo, privateData);
            if (calculation == null) {
                return;
            }
            settleQuotaDelta(task, privateData, calculation, "Task quota settlement");
        } catch (RuntimeException exception) {
            log.error("Task quota settlement failed, taskId={}, reason={}", task.getTaskId(), exception.getMessage());
        }
    }

    private QuotaCalculationResult resolveActualQuota(TaskEntity task,
                                                      TaskInfo taskInfo,
                                                      TaskPrivateData privateData) {
        TaskBillingContext billingContext = privateData.getBillingContext();
        // 按次任务在提交时已完成固定扣费，不再随着完成状态调整。
        if (billingContext != null && Boolean.TRUE.equals(billingContext.getPerCallBilling())) {
            return null;
        }
        TaskAdapter adapter = taskAdapterRegistry.find(task.getPlatform()).orElse(null);
        // 平台适配器的最终额度优先于通用 token 重算。
        int adapterQuota = adapter == null ? 0 : adapter.adjustBillingOnComplete(task, taskInfo);
        if (adapterQuota > 0) {
            return new QuotaCalculationResult(adapterQuota, null);
        }
        if (taskInfo.getTotalTokens() == null || taskInfo.getTotalTokens() <= 0 || billingContext == null) {
            return null;
        }
        return calculateTokenQuota(task, taskInfo.getTotalTokens(), billingContext);
    }

    private QuotaCalculationResult calculateTokenQuota(TaskEntity task,
                                                       int totalTokens,
                                                       TaskBillingContext billingContext) {
        String modelName = billingContext.getOriginModelName();
        if (modelName == null || modelName.isBlank() || task.getGroup() == null || task.getGroup().isBlank()) {
            return new QuotaCalculationResult(0, null);
        }
        BillingRatioSnapshot ratioSnapshot = billingRatioService.resolve(modelName, task.getGroup());
        // Go 在完成时读取当前模型和分组倍率，快照只保留附加倍率。
        if (ratioSnapshot.getModelRatio().signum() <= 0) {
            return new QuotaCalculationResult(0, null);
        }
        BigDecimal adjustedTokens = BigDecimal.valueOf(totalTokens).multiply(otherRatioMultiplier(billingContext));
        return billingQuotaCalculator.calculateRatioQuotaChecked(
                adjustedTokens,
                ratioSnapshot.getModelRatio(),
                ratioSnapshot.getGroupRatio());
    }

    private BigDecimal otherRatioMultiplier(TaskBillingContext billingContext) {
        BigDecimal multiplier = BigDecimal.ONE;
        if (billingContext.getOtherRatios() == null) {
            return multiplier;
        }
        for (Double ratio : billingContext.getOtherRatios().values()) {
            if (ratio != null && ratio >= 0D) {
                multiplier = multiplier.multiply(BigDecimal.valueOf(ratio));
            }
        }
        return multiplier;
    }

    private void settleQuotaDelta(TaskEntity task,
                                  TaskPrivateData privateData,
                                  QuotaCalculationResult calculation,
                                  String reason) {
        int actualQuota = calculation.getQuota();
        int preConsumedQuota = task.getQuota() == null ? 0 : task.getQuota();
        int quotaDelta = actualQuota - preConsumedQuota;
        if (quotaDelta == 0) {
            return;
        }
        // 资金调整先于任务额度回写，与 Go 的 RecalculateTaskQuota 顺序一致。
        taskFundingAdjustmentService.adjust(task, privateData, quotaDelta);
        task.setQuota(actualQuota);
        if (!taskRepository.updateQuota(task.getId(), actualQuota)) {
            log.error("Task quota persistence failed, taskId={}, actualQuota={}", task.getTaskId(), actualQuota);
        }
        if (quotaDelta > 0) {
            recordAdditionalUsage(task, quotaDelta);
        }
        recordSettlementLog(task, privateData, preConsumedQuota, actualQuota, quotaDelta, reason,
                calculation.getClamp());
        log.info("Task quota settled, taskId={}, preConsumedQuota={}, actualQuota={}, delta={}",
                task.getTaskId(), preConsumedQuota, actualQuota, quotaDelta);
    }

    private void recordAdditionalUsage(TaskEntity task, int quotaDelta) {
        // Go 仅在补扣差额时补记用户请求数和渠道已用额度。
        usageAccountingWriteService.record(task.getUserId(), task.getChannelId(), quotaDelta);
    }

    private void recordSettlementLog(TaskEntity task,
                                     TaskPrivateData privateData,
                                     int preConsumedQuota,
                                     int actualQuota,
                                     int quotaDelta,
                                     String reason,
                                     QuotaClamp quotaClamp) {
        if (!logRepository.isPersistenceAvailable()) {
            return;
        }
        LogEntity logEntity = new LogEntity();
        // 前端根据消费或退款日志类型展示本次差额方向。
        logEntity.setUserId(task.getUserId());
        logEntity.setTokenId(privateData.getTokenId());
        logEntity.setModelName(resolveModelName(privateData));
        logEntity.setChannelId(task.getChannelId());
        logEntity.setType(quotaDelta > 0 ? LOG_TYPE_CONSUME : LOG_TYPE_REFUND);
        logEntity.setContent(reason);
        logEntity.setQuota(Math.abs(quotaDelta));
        logEntity.setPromptTokens(0);
        logEntity.setCompletionTokens(0);
        logEntity.setUseTime(0);
        logEntity.setIsStream(false);
        logEntity.setLogGroup(task.getGroup());
        logEntity.setOther(writeSettlementOther(task, privateData, preConsumedQuota, actualQuota, quotaClamp));
        logEntity.setCreatedAt(clock.instant().getEpochSecond());
        logRepository.insert(logEntity);
    }

    private String resolveModelName(TaskPrivateData privateData) {
        return privateData.getBillingContext() == null ? "" : privateData.getBillingContext().getOriginModelName();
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

    private String writeSettlementOther(TaskEntity task,
                                        TaskPrivateData privateData,
                                        int preConsumedQuota,
                                        int actualQuota,
                                        QuotaClamp quotaClamp) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("task_id", task.getTaskId());
            other.put("billing_source", privateData.getBillingSource());
            other.put("pre_consumed_quota", preConsumedQuota);
            other.put("actual_quota", actualQuota);
            if (quotaClamp != null) {
                Map<String, Object> adminInfo = new LinkedHashMap<>();
                adminInfo.put("quota_saturation", quotaClamp.toAuditMap());
                other.put("admin_info", adminInfo);
            }
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            return "{}";
        }
    }
}
