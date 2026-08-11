package com.tingyao.ai.newapi.domain.relay.service;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityService;
import com.tingyao.ai.newapi.domain.channel.affinity.observation.ChannelAffinityObservationService;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.perf.RelayPerformanceSampler;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayNonStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.override.StatusCodeMappingService;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RelayContextFactory;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamService;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamLineProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
@Service
public class RelayOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(RelayOrchestrator.class);

    private final RelayContextFactory relayContextFactory;
    private final OpenAiCompatibleAdapter openAiCompatibleAdapter;
    private final RelayPostActionService relayPostActionService;
    private final RelayStreamService relayStreamService;
    private final RetryDecisionService retryDecisionService;
    private final RelayBillingService relayBillingService;
    private final RelayPrecheckService relayPrecheckService;
    private final RelayViolationFeeService relayViolationFeeService;
    private final RelayUsageAccountingService relayUsageAccountingService;
    private final RelayPerformanceSampler relayPerformanceSampler;
    private final ChannelDisableTrigger channelDisableTrigger;
    private final ChannelAffinityService channelAffinityService;
    private final ChannelAffinityObservationService channelAffinityObservationService;
    private final StatusCodeMappingService statusCodeMappingService;

    public RelayOrchestrator(RelayContextFactory relayContextFactory,
                             OpenAiCompatibleAdapter openAiCompatibleAdapter,
                             RelayPostActionService relayPostActionService,
                             RelayStreamService relayStreamService,
                             RetryDecisionService retryDecisionService,
                             RelayBillingService relayBillingService,
                             RelayPrecheckService relayPrecheckService,
                             RelayViolationFeeService relayViolationFeeService,
                             RelayUsageAccountingService relayUsageAccountingService,
                             RelayPerformanceSampler relayPerformanceSampler,
                             ChannelDisableTrigger channelDisableTrigger,
                             ChannelAffinityService channelAffinityService,
                             ChannelAffinityObservationService channelAffinityObservationService,
                             StatusCodeMappingService statusCodeMappingService) {
        this.relayContextFactory = relayContextFactory;
        this.openAiCompatibleAdapter = openAiCompatibleAdapter;
        this.relayPostActionService = relayPostActionService;
        this.relayStreamService = relayStreamService;
        this.retryDecisionService = retryDecisionService;
        this.relayBillingService = relayBillingService;
        this.relayPrecheckService = relayPrecheckService;
        this.relayViolationFeeService = relayViolationFeeService;
        this.relayUsageAccountingService = relayUsageAccountingService;
        this.relayPerformanceSampler = relayPerformanceSampler;
        this.channelDisableTrigger = channelDisableTrigger;
        this.channelAffinityService = channelAffinityService;
        this.channelAffinityObservationService = channelAffinityObservationService;
        this.statusCodeMappingService = statusCodeMappingService;
    }

    public RelayHttpResponse relayChatCompletion(TokenContext tokenContext, ValidatedRelayChatRequest validatedRequest) {
        return relayChatCompletion(tokenContext, validatedRequest, openAiCompatibleAdapter);
    }

    /** 协议入口只替换上游适配器，复用既有选路、账务和失败治理流程。 */
    public RelayHttpResponse relayChatCompletion(TokenContext tokenContext,
                                                  ValidatedRelayChatRequest validatedRequest,
                                                  RelayNonStreamUpstreamClient upstreamClient) {
        relayPrecheckService.checkBeforeRelay(tokenContext, validatedRequest);
        long startTime = System.currentTimeMillis();
        int retryIndex = 0;
        AutoGroupRetryState autoGroupRetryState = new AutoGroupRetryState();
        BusinessException lastFailure = null;
        BillingSession retainedBillingSession = null;
        ChannelAffinityPreselectResult retainedAffinityPreselect = null;
        while (retryDecisionService.canAttemptWithAutoGroup(tokenContext, retryIndex, autoGroupRetryState)) {
            RelayContext relayContext = buildRetryContext(tokenContext, validatedRequest, retryIndex, autoGroupRetryState);
            if (retryIndex == 0 && relayContext.getAffinityPreselect().isMatched()) {
                retainedAffinityPreselect = relayContext.getAffinityPreselect();
            } else if (retainedAffinityPreselect != null) {
                relayContext = relayContext.withAffinityPreselect(retainedAffinityPreselect);
            }
            BillingSession billingSession = retainedBillingSession;
            try {
                if (billingSession == null || retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    billingSession = relayBillingService.reserve(relayContext);
                    if (!retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                        retainedBillingSession = billingSession;
                    }
                }
                relayContext.setBillingSession(billingSession);
                RelayHttpResponse relayHttpResponse = upstreamClient.invoke(relayContext);
                if (!retryDecisionService.shouldRetry(
                        relayHttpResponse.getStatusCode().value(),
                        null,
                        tokenContext.getSpecificChannelId() != null,
                        retryIndex,
                        retryDecisionService.allowsCrossGroupRetry(tokenContext),
                        shouldSkipRetryOnAffinityFailure(relayContext)
                )) {
                    RelayUsageSnapshot usageSnapshot = relayPostActionService.resolveNonStreamUsage(
                            relayContext,
                            relayHttpResponse
                    );
                    completeBilling(billingSession, relayHttpResponse, usageSnapshot, relayContext);
                    relayPostActionService.recordNonStreamResult(
                            relayContext,
                            relayHttpResponse,
                            usageSnapshot,
                            System.currentTimeMillis() - startTime
                    );
                    relayPerformanceSampler.recordNonStream(
                            relayContext,
                            startTime,
                            isSuccessfulStatus(relayHttpResponse),
                            usageSnapshot == null ? 0L : usageSnapshot.getCompletionTokens()
                    );
                    return statusCodeMappingService.apply(
                            relayHttpResponse,
                            relayContext.getSelectedChannel().getStatusCodeMapping()
                    );
                }
                log.warn(
                        "Relay upstream response is retryable, model={}, channelId={}, status={}, retryIndex={}",
                        relayContext.getRequestModel(),
                        relayContext.getSelectedChannel().getId(),
                        relayHttpResponse.getStatusCode().value(),
                        retryIndex
                );
                if (retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    refundBillingIfReserved(billingSession);
                }
            } catch (BusinessException exception) {
                exception = relayViolationFeeService.normalizeForRetry(exception);
                lastFailure = exception;
                if (!retryDecisionService.shouldRetry(null, exception, tokenContext.getSpecificChannelId() != null,
                        retryIndex, retryDecisionService.allowsCrossGroupRetry(tokenContext),
                        shouldSkipRetryOnAffinityFailure(relayContext))) {
                    refundBillingIfReserved(billingSession);
                    if (billingSession != null) {
                        recordFailureSafely(relayContext, exception, System.currentTimeMillis() - startTime);
                    }
                    relayPerformanceSampler.recordNonStream(relayContext, startTime, false, 0L);
                    relayViolationFeeService.chargeIfNeeded(relayContext, exception);
                    triggerChannelDisableAsync(relayContext, exception);
                    throw exception;
                }
                if (billingSession != null) {
                    recordFailureSafely(relayContext, exception, System.currentTimeMillis() - startTime);
                    if (retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                        refundBillingIfReserved(billingSession);
                    }
                }
                log.warn(
                        "Relay upstream request failed and will retry, model={}, channelId={}, retryIndex={}, reason={}",
                        relayContext.getRequestModel(),
                        relayContext.getSelectedChannel().getId(),
                        retryIndex,
                        exception.getMessage()
                );
            } catch (RuntimeException exception) {
                refundBillingIfReserved(billingSession);
                recordFailureSafely(
                        relayContext,
                        new BusinessException(ErrorCode.SYSTEM_ERROR, exception.getMessage()),
                        System.currentTimeMillis() - startTime
                );
                relayPerformanceSampler.recordNonStream(relayContext, startTime, false, 0L);
                throw exception;
            }
            retryDecisionService.advanceAutoGroupRetry(tokenContext, autoGroupRetryState);
            retryIndex++;
        }
        if (lastFailure != null) {
            refundBillingIfReserved(retainedBillingSession);
            throw lastFailure;
        }
        refundBillingIfReserved(retainedBillingSession);
        throw new BusinessException(ErrorCode.BAD_GATEWAY, "Relay upstream retry attempts exhausted");
    }

    public RelayStreamHttpResponse relayStreamChatCompletion(TokenContext tokenContext,
                                                             ValidatedRelayChatRequest validatedRequest) {
        return relayStreamChatCompletion(tokenContext, validatedRequest, openAiCompatibleAdapter, null);
    }

    /** 流式协议入口仅替换上游连接和事件处理，编排治理保持一致。 */
    public RelayStreamHttpResponse relayStreamChatCompletion(TokenContext tokenContext,
                                                             ValidatedRelayChatRequest validatedRequest,
                                                             RelayStreamUpstreamClient upstreamClient,
                                                             RelayStreamLineProcessor lineProcessor) {
        relayPrecheckService.checkBeforeRelay(tokenContext, validatedRequest);
        RelayContext relayContext = relayContextFactory.build(tokenContext, validatedRequest);
        BillingSession billingSession = relayBillingService.reserve(relayContext);
        relayContext.setBillingSession(billingSession);
        long startTime = System.currentTimeMillis();
        try {
            RelayStreamUpstreamResponse upstreamResponse = upstreamClient.openStream(relayContext);
            RelayStreamHttpResponse relayStreamResponse = relayStreamService.buildStreamResponse(
                    relayContext,
                    upstreamResponse,
                    billingSession,
                    startTime,
                    lineProcessor
            );
            return statusCodeMappingService.apply(
                    relayStreamResponse,
                    relayContext.getSelectedChannel().getStatusCodeMapping()
            );
        } catch (BusinessException exception) {
            refundBillingIfReserved(billingSession);
            relayPostActionService.recordFailure(relayContext, exception, System.currentTimeMillis() - startTime);
            relayPerformanceSampler.recordStream(relayContext, startTime, 0L, false, 0L);
            relayViolationFeeService.chargeIfNeeded(relayContext, exception);
            triggerChannelDisableAsync(relayContext, exception);
            throw exception;
        }
    }

    private void completeBilling(BillingSession billingSession,
                                 RelayHttpResponse relayHttpResponse,
                                 RelayUsageSnapshot usageSnapshot,
                                 RelayContext relayContext) {
        if (isSuccessfulStatus(relayHttpResponse)) {
            int actualQuota = relayBillingService.settle(billingSession, usageSnapshot);
            relayPostActionService.aggregateSettledQuotaData(relayContext, usageSnapshot, actualQuota);
            if (hasBillableUsage(usageSnapshot)) {
                relayUsageAccountingService.recordSettledUsage(relayContext, actualQuota);
            }
            channelAffinityObservationService.observeUsage(relayContext.getAffinityPreselect(), usageSnapshot);
            recordAffinityOnSuccess(relayContext);
            return;
        }
        relayBillingService.refund(billingSession);
        relayViolationFeeService.chargeIfNeeded(relayContext, relayHttpResponse);
    }

    /**
     * 成功后写入亲和性缓存
     * ChannelAffinityService 内部按 switch_on_success 决定写最终 channel 或首轮 channel
     */
    private void recordAffinityOnSuccess(RelayContext relayContext) {
        if (relayContext == null
                || relayContext.getSelectedChannel() == null
                || relayContext.getSelectedChannel().getId() == null) {
            return;
        }
        channelAffinityService.recordSuccess(
                relayContext.getAffinityPreselect(),
                relayContext.getSelectedChannel().getId()
        );
    }

    private boolean isSuccessfulStatus(RelayHttpResponse relayHttpResponse) {
        int statusCode = relayHttpResponse.getStatusCode().value();
        return statusCode >= 200 && statusCode < 300;
    }

    private boolean hasBillableUsage(RelayUsageSnapshot usageSnapshot) {
        return usageSnapshot != null && usageSnapshot.getTotalTokens() > 0;
    }

    private boolean shouldSkipRetryOnAffinityFailure(RelayContext relayContext) {
        return relayContext != null
                && relayContext.getAffinityPreselect() != null
                && relayContext.getAffinityPreselect().isSkipRetryOnFailure();
    }

    private RelayContext buildRetryContext(TokenContext tokenContext, ValidatedRelayChatRequest request,
                                           int retryIndex, AutoGroupRetryState state) {
        if ("auto".equals(tokenContext.getTokenGroup())) {
            return relayContextFactory.build(tokenContext, request, retryIndex, null, state);
        }
        return relayContextFactory.build(tokenContext, request, retryIndex, null);
    }

    private void refundBillingIfReserved(BillingSession billingSession) {
        if (billingSession != null) {
            relayBillingService.refund(billingSession);
        }
    }

    private void recordFailureSafely(RelayContext relayContext, BusinessException exception, long latencyMillis) {
        try {
            relayPostActionService.recordFailure(relayContext, exception, latencyMillis);
        } catch (RuntimeException logException) {
            log.warn("Relay failure log skipped, model={}, channelId={}, reason={}",
                    relayContext.getRequestModel(),
                    relayContext.getSelectedChannel().getId(),
                    logException.getMessage());
        }
    }

    /**
     * 触发渠道自动禁用判定（异步）
     * 对齐 Go controller/relay.go processChannelError + gopool.Go(DisableChannel)
     * 委托 ChannelDisableTrigger 统一构造上下文并提交独立执行器
     */
    private void triggerChannelDisableAsync(RelayContext relayContext, RuntimeException exception) {
        if (relayContext == null || relayContext.getSelectedChannel() == null) {
            return;
        }
        channelDisableTrigger.triggerAsync(
                relayContext.getSelectedChannel(),
                relayContext.isMultiKey(),
                relayContext.getUsingKey(),
                exception
        );
    }
}
