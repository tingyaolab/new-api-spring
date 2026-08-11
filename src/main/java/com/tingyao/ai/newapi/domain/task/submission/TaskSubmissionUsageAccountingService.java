package com.tingyao.ai.newapi.domain.task.submission;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.routing.TaskRouteContext;
import com.tingyao.ai.newapi.domain.usage.UsageAccountingWriteService;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 记录已受理任务的消费日志与渠道使用量。 */
@Service
public class TaskSubmissionUsageAccountingService {

    private static final Logger log = LoggerFactory.getLogger(TaskSubmissionUsageAccountingService.class);
    private static final int LOG_TYPE_CONSUME = 2;

    private final LogRepository logRepository;
    private final UsageAccountingWriteService usageAccountingWriteService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public TaskSubmissionUsageAccountingService(LogRepository logRepository,
                                                 UsageAccountingWriteService usageAccountingWriteService,
                                                 ObjectMapper objectMapper,
                                                 Clock clock) {
        this.logRepository = logRepository;
        this.usageAccountingWriteService = usageAccountingWriteService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /** 上游已受理后记录初始全额预扣对应的消费统计。 */
    public void recordAcceptedSubmission(TokenContext tokenContext,
                                          TaskSubmitRequest request,
                                          TaskRouteContext routeContext,
                                          BillingSnapshot billingSnapshot,
                                          TaskSubmitResult submitResult) {
        if (tokenContext == null || routeContext == null || billingSnapshot == null || submitResult == null) {
            return;
        }
        // 与 Go LogTaskConsumption 一致，日志和统计失败不能改变已受理结果。
        recordConsumeLog(tokenContext, request, routeContext, billingSnapshot, submitResult);
        recordUsageCounters(tokenContext.getUserId(), routeContext.getSelectedChannel().getId(), submitResult.getQuota(),
                submitResult.getPublicTaskId());
    }

    private void recordConsumeLog(TokenContext tokenContext,
                                  TaskSubmitRequest request,
                                  TaskRouteContext routeContext,
                                  BillingSnapshot billingSnapshot,
                                  TaskSubmitResult submitResult) {
        if (!logRepository.isPersistenceAvailable()) {
            return;
        }
        try {
            // 消费日志保留提交时快照，终态轮询不再读取当前价格配置。
            LogEntity logEntity = new LogEntity();
            logEntity.setUserId(tokenContext.getUserId());
            logEntity.setTokenId(tokenContext.getTokenId());
            logEntity.setTokenName(tokenContext.getTokenName());
            logEntity.setModelName(routeContext.getOriginModelName());
            logEntity.setChannelId(routeContext.getSelectedChannel().getId());
            logEntity.setType(LOG_TYPE_CONSUME);
            logEntity.setContent(buildLogContent(request, billingSnapshot));
            logEntity.setQuota(submitResult.getQuota());
            logEntity.setPromptTokens(0);
            logEntity.setCompletionTokens(0);
            logEntity.setUseTime(0);
            logEntity.setIsStream(false);
            logEntity.setLogGroup(routeContext.getEffectiveGroup());
            logEntity.setOther(writeOther(request, routeContext, billingSnapshot, submitResult));
            logEntity.setCreatedAt(clock.instant().getEpochSecond());
            logRepository.insert(logEntity);
        } catch (RuntimeException exception) {
            log.warn("Task submission consume log skipped, taskId={}, reason={}",
                    submitResult.getPublicTaskId(), exception.getMessage());
        }
    }

    private void recordUsageCounters(Integer userId, Integer channelId, int quota, String taskId) {
        // 用户已用额度在预扣阶段更新，这里只补齐请求数和渠道已用额度。
        try {
            usageAccountingWriteService.record(userId, channelId, quota);
        } catch (RuntimeException exception) {
            log.warn("Task usage accounting failed, taskId={}, userId={}, channelId={}, reason={}",
                    taskId, userId, channelId, exception.getMessage());
        }
    }

    private String buildLogContent(TaskSubmitRequest request, BillingSnapshot billingSnapshot) {
        String action = request == null || request.getAction() == null ? "" : request.getAction();
        // 按次计费沿用 Go 任务日志的可读标识。
        return billingSnapshot.isUsePrice() ? "操作 " + action + "，按次计费" : "操作 " + action;
    }

    private String writeOther(TaskSubmitRequest request,
                              TaskRouteContext routeContext,
                              BillingSnapshot billingSnapshot,
                              TaskSubmitResult submitResult) {
        Map<String, Object> other = new LinkedHashMap<>();
        // task_id 是 Spring 补充字段，用于关联独立的任务记录。
        other.put("is_task", true);
        other.put("task_id", submitResult.getPublicTaskId());
        if (request != null && request.getRequestPath() != null && !request.getRequestPath().isBlank()) {
            other.put("request_path", request.getRequestPath());
        }
        other.put("model_price", billingSnapshot.getModelPrice());
        if (billingSnapshot.getModelRatio() != null && billingSnapshot.getModelRatio().signum() > 0) {
            other.put("model_ratio", billingSnapshot.getModelRatio());
        }
        other.put("group_ratio", billingSnapshot.getGroupRatio());
        if (!routeContext.getOriginModelName().equals(routeContext.getUpstreamModelName())) {
            other.put("is_model_mapped", true);
            other.put("upstream_model_name", routeContext.getUpstreamModelName());
        }
        try {
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            // 日志扩展字段序列化失败时保留基础消费记录。
            return "{}";
        }
    }
}
