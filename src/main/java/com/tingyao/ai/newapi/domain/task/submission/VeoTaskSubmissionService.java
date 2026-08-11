package com.tingyao.ai.newapi.domain.task.submission;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSessionService;
import com.tingyao.ai.newapi.domain.billing.funding.FundingSource;
import com.tingyao.ai.newapi.domain.billing.funding.SubscriptionFundingSource;
import com.tingyao.ai.newapi.domain.billing.model.TaskBillingReserveRequest;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskAdapterRegistry;
import com.tingyao.ai.newapi.domain.task.TaskIdGenerator;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.model.TaskUpstreamContext;
import com.tingyao.ai.newapi.domain.task.routing.TaskRouteContext;
import com.tingyao.ai.newapi.domain.task.routing.TaskRouteContextFactory;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityService;
import com.tingyao.ai.newapi.domain.task.submission.model.TaskSubmissionContext;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class VeoTaskSubmissionService {

    private static final Logger log = LoggerFactory.getLogger(VeoTaskSubmissionService.class);

    private final TaskAdapterRegistry taskAdapterRegistry;
    private final TaskRouteContextFactory taskRouteContextFactory;
    private final BillingSessionService billingSessionService;
    private final TaskSubmissionPersistenceService taskSubmissionPersistenceService;
    private final TaskSubmissionUsageAccountingService taskSubmissionUsageAccountingService;
    private final ChannelDisableTrigger channelDisableTrigger;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RetryDecisionService retryDecisionService;
    private final ChannelAffinityService channelAffinityService;

    @Autowired
    public VeoTaskSubmissionService(TaskAdapterRegistry taskAdapterRegistry,
                                          TaskRouteContextFactory taskRouteContextFactory,
                                          BillingSessionService billingSessionService,
                                          TaskSubmissionPersistenceService taskSubmissionPersistenceService,
                                          TaskSubmissionUsageAccountingService taskSubmissionUsageAccountingService,
                                          ChannelDisableTrigger channelDisableTrigger,
                                          ObjectMapper objectMapper,
                                          Clock clock,
                                          RetryDecisionService retryDecisionService,
                                          ChannelAffinityService channelAffinityService) {
        this.taskAdapterRegistry = taskAdapterRegistry;
        this.taskRouteContextFactory = taskRouteContextFactory;
        this.billingSessionService = billingSessionService;
        this.taskSubmissionPersistenceService = taskSubmissionPersistenceService;
        this.taskSubmissionUsageAccountingService = taskSubmissionUsageAccountingService;
        this.channelDisableTrigger = channelDisableTrigger;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.retryDecisionService = retryDecisionService;
        this.channelAffinityService = channelAffinityService;
    }

    /** 保留既有测试和非 Spring 构造入口的默认重试规则。 */
    public VeoTaskSubmissionService(TaskAdapterRegistry taskAdapterRegistry,
                                    TaskRouteContextFactory taskRouteContextFactory,
                                    BillingSessionService billingSessionService,
                                    TaskSubmissionPersistenceService taskSubmissionPersistenceService,
                                    TaskSubmissionUsageAccountingService taskSubmissionUsageAccountingService,
                                    ChannelDisableTrigger channelDisableTrigger,
                                    ObjectMapper objectMapper,
                                    Clock clock) {
        this(taskAdapterRegistry, taskRouteContextFactory, billingSessionService, taskSubmissionPersistenceService,
                taskSubmissionUsageAccountingService, channelDisableTrigger, objectMapper, clock,
                new RetryDecisionService(), null);
    }

    /** 编排 Veo 单次提交的选路、预扣、上游调用和任务落库。 */
    public TaskSubmitResult submit(TokenContext tokenContext, TaskSubmitRequest request) {
        String modelName = resolveModelName(request);
        int retryIndex = 0;
        AutoGroupRetryState retryState = new AutoGroupRetryState();
        BillingSession retainedBillingSession = null;
        while (retryDecisionService.canAttemptWithAutoGroup(tokenContext, retryIndex, retryState)) {
            TaskRouteContext routeContext = null;
            BillingSession billingSession = retainedBillingSession;
            try {
                routeContext = taskRouteContextFactory.build(tokenContext, modelName, request, retryIndex, retryState);
                int channelType = routeContext.getSelectedChannel().getType();
                ensureSupportedChannelType(channelType);
                TaskAdapter adapter = taskAdapterRegistry.require(String.valueOf(channelType));
                adapter.validateRequestAndSetAction(request);
                Map<String, Double> otherRatios = adapter.estimateBilling(request);
                if (billingSession == null || retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    billingSession = reserveBilling(tokenContext, routeContext, otherRatios);
                    if (!retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                        retainedBillingSession = billingSession;
                    }
                }
                TaskSubmitResult submitResult = submitWithRoute(tokenContext, request, routeContext, adapter, otherRatios, billingSession);
                recordAffinityOnSuccess(routeContext);
                return submitResult;
            } catch (RuntimeException exception) {
                triggerChannelGovernance(routeContext, exception);
                if (!isRetryableTaskFailure(exception) || !retryDecisionService.shouldRetry(resolveUpstreamStatus(exception), exception,
                        tokenContext.getSpecificChannelId() != null, retryIndex,
                        retryDecisionService.allowsCrossGroupRetry(tokenContext),
                        routeContext != null && routeContext.getAffinityPreselect().isSkipRetryOnFailure())) {
                    refundOnSubmitFailure(billingSession, exception);
                    throw exception;
                }
                if (retryDecisionService.allowsCrossGroupRetry(tokenContext) && billingSession != null) {
                    refundOnSubmitFailure(billingSession, exception);
                }
                log.warn("Task upstream request failed and will retry, model={}, channelId={}, retryIndex={}, reason={}",
                        modelName, routeContext == null ? null : routeContext.getSelectedChannel().getId(),
                        retryIndex, exception.getMessage());
                retryDecisionService.advanceAutoGroupRetry(tokenContext, retryState);
                retryIndex++;
            }
        }
        if (retainedBillingSession != null) {
            refundOnSubmitFailure(retainedBillingSession, null);
        }
        throw new BusinessException(ErrorCode.BAD_GATEWAY, "Task upstream retry attempts exhausted");
    }

    private TaskSubmitResult submitWithRoute(TokenContext tokenContext, TaskSubmitRequest request,
                                               TaskRouteContext routeContext, TaskAdapter adapter,
                                               Map<String, Double> otherRatios, BillingSession billingSession) {
        String publicTaskId = TaskIdGenerator.generate();
        // 公开 ID 在上游调用前生成，后续适配器可安全用于客户端响应。
        TaskSubmitResult submitResult = adapter.submit(request, new TaskUpstreamContext(
                    routeContext.getSelectedChannel().getBaseUrl(),
                    routeContext.getUsingKey(),
                    routeContext.getUpstreamModelName(),
                    null,
                    routeContext.getSelectedChannel()));
            submitResult.setPublicTaskId(publicTaskId);
            submitResult.setQuota(billingSession.getSnapshot().getReservedQuota());
            settleAfterSubmit(billingSession, submitResult.getQuota(), submitResult.getPublicTaskId());
            recordAcceptedUsage(tokenContext, request, routeContext, billingSession, submitResult);
            persistAcceptedTask(tokenContext, request, routeContext, billingSession, otherRatios, submitResult);
            submitResult.setClientResponseBody(buildPublicResponse(submitResult, routeContext));
        return submitResult;
    }

    private Integer resolveUpstreamStatus(RuntimeException exception) {
        if (exception instanceof com.tingyao.ai.newapi.common.error.ChannelUpstreamException upstreamException) {
            return upstreamException.getUpstreamStatusCode();
        }
        return null;
    }

    private boolean isRetryableTaskFailure(RuntimeException exception) {
        return exception instanceof com.tingyao.ai.newapi.common.error.ChannelUpstreamException upstreamException
                && !upstreamException.isSkipRetry();
    }

    private void recordAffinityOnSuccess(TaskRouteContext context) {
        if (channelAffinityService != null && context.getSelectedChannel().getId() != null) {
            channelAffinityService.recordSuccess(context.getAffinityPreselect(), context.getSelectedChannel().getId());
        }
    }

    private void ensureSupportedChannelType(int channelType) {
        if (channelType != ChannelConstants.TYPE_GEMINI && channelType != ChannelConstants.TYPE_VERTEX_AI) {
            // Sora 真实提交后置，必须在预扣前阻断任何非 Veo 已实现平台。
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED, "Task platform is not implemented: " + channelType);
        }
    }

    private void recordAcceptedUsage(TokenContext tokenContext,
                                     TaskSubmitRequest request,
                                     TaskRouteContext routeContext,
                                     BillingSession billingSession,
                                     TaskSubmitResult submitResult) {
        taskSubmissionUsageAccountingService.recordAcceptedSubmission(tokenContext, request, routeContext,
                billingSession.getSnapshot(), submitResult);
    }

    private void triggerChannelGovernance(TaskRouteContext routeContext, RuntimeException exception) {
        if (routeContext == null || routeContext.getSelectedChannel() == null) {
            return;
        }
        // 仅真实上游异常会携带状态码，其他参数或落库错误不能影响渠道状态。
        if (exception instanceof com.tingyao.ai.newapi.common.error.ChannelUpstreamException) {
            channelDisableTrigger.triggerAsync(routeContext.getSelectedChannel(), routeContext.isMultiKey(),
                    routeContext.getUsingKey(), exception);
        }
    }

    private String resolveModelName(TaskSubmitRequest request) {
        if (request == null || request.getBodyBytes() == null || request.getBodyBytes().length == 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task submit request body is required");
        }
        try {
            JsonNode root = objectMapper.readTree(request.getBodyBytes());
            // 任务模型决定渠道候选集和固定价格，不能从上游模型反推。
            String modelName = root == null ? "" : root.path("model").asText("").trim();
            if (modelName.isBlank()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task model is required");
            }
            return modelName;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task submit request is invalid");
        }
    }

    private BillingSession reserveBilling(TokenContext tokenContext,
                                          TaskRouteContext routeContext,
                                          Map<String, Double> otherRatios) {
        TaskBillingReserveRequest reserveRequest = new TaskBillingReserveRequest(
                // 每次提交生成新的订阅预扣幂等键，重试由后续编排层显式复用。
                UUID.randomUUID().toString(), tokenContext.getUserId(), tokenContext.getTokenId(),
                routeContext.getOriginModelName(), routeContext.getEffectiveGroup(),
                routeContext.getSelectedChannel().getType(), otherRatios);
        return billingSessionService.reserveTask(reserveRequest);
    }

    private void settleAfterSubmit(BillingSession billingSession, int actualQuota, String publicTaskId) {
        try {
            billingSessionService.settle(billingSession, actualQuota);
        } catch (RuntimeException exception) {
            // Go 记录结算异常后仍保留已经受理的任务，避免误报上游提交失败。
            log.error("Task submit billing settlement failed, taskId={}, reason={}", publicTaskId, exception.getMessage());
        }
    }

    private void persistAcceptedTask(TokenContext tokenContext,
                                     TaskSubmitRequest request,
                                     TaskRouteContext routeContext,
                                     BillingSession billingSession,
                                     Map<String, Double> otherRatios,
                                     TaskSubmitResult submitResult) {
        try {
            // 私有上游 ID、密钥和计费快照只在持久化上下文中流转。
            taskSubmissionPersistenceService.persist(buildPersistenceContext(
                    tokenContext, request, routeContext, billingSession, otherRatios), submitResult);
        } catch (RuntimeException exception) {
            // 与 Go 一致：上游已受理后落库失败只记录服务端错误，不回滚上游任务。
            log.error("Task submission persistence failed, taskId={}, reason={}",
                    submitResult.getPublicTaskId(), exception.getMessage());
        }
    }

    private TaskSubmissionContext buildPersistenceContext(TokenContext tokenContext,
                                                           TaskSubmitRequest request,
                                                           TaskRouteContext routeContext,
                                                           BillingSession billingSession,
                                                           Map<String, Double> otherRatios) {
        TaskSubmissionContext context = new TaskSubmissionContext();
        context.setUserId(tokenContext.getUserId());
        context.setTokenId(tokenContext.getTokenId());
        context.setGroup(routeContext.getEffectiveGroup());
        context.setChannelId(routeContext.getSelectedChannel().getId());
        context.setChannelType(routeContext.getSelectedChannel().getType());
        context.setPlatform(String.valueOf(routeContext.getSelectedChannel().getType()));
        context.setAction(request.getAction());
        context.setOriginModelName(routeContext.getOriginModelName());
        context.setUpstreamModelName(routeContext.getUpstreamModelName());
        context.setChannelKey(routeContext.getUsingKey());
        context.setBillingSnapshot(billingSession.getSnapshot());
        // 冻结本次估算倍率，终态差额结算不得读取后来变更的配置。
        context.setOtherRatios(otherRatios);
        applyFundingSource(context, billingSession.getFundingSource());
        return context;
    }

    private void applyFundingSource(TaskSubmissionContext context, FundingSource fundingSource) {
        if (fundingSource == null) {
            return;
        }
        context.setBillingSource(fundingSource.source());
        if (fundingSource instanceof SubscriptionFundingSource subscriptionFundingSource
                && subscriptionFundingSource.getPreConsumeResult() != null) {
            context.setSubscriptionId(subscriptionFundingSource.getPreConsumeResult().getUserSubscriptionId());
        }
    }

    private byte[] buildPublicResponse(TaskSubmitResult submitResult, TaskRouteContext routeContext) {
        try {
            // 客户端只获得公开任务状态，不暴露上游 operation name。
            ObjectNode response = objectMapper.createObjectNode();
            response.put("id", submitResult.getPublicTaskId());
            response.put("task_id", submitResult.getPublicTaskId());
            response.put("object", "video");
            response.put("model", routeContext.getOriginModelName());
            response.put("status", "queued");
            response.put("progress", 0);
            response.put("created_at", clock.instant().getEpochSecond());
            response.put("completed_at", 0);
            return objectMapper.writeValueAsBytes(response);
        } catch (Exception exception) {
            throw new IllegalStateException("Task public response serialization failed", exception);
        }
    }

    private void refundOnSubmitFailure(BillingSession billingSession, RuntimeException exception) {
        // 结算后的任务已进入终态补偿链，提交阶段不能再次退款。
        if (billingSession == null || billingSession.isSettled() || billingSession.isRefunded()) {
            return;
        }
        try {
            billingSessionService.refund(billingSession);
        } catch (RuntimeException refundException) {
            log.error("Task submit billing refund failed, reason={}", refundException.getMessage());
        }
    }
}
