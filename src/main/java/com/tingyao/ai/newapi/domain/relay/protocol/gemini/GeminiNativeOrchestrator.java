package com.tingyao.ai.newapi.domain.relay.protocol.gemini;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityService;
import com.tingyao.ai.newapi.domain.channel.affinity.observation.ChannelAffinityObservationService;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.perf.RelayPerformanceSampler;
import com.tingyao.ai.newapi.domain.relay.channel.gemini.GeminiNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.override.StatusCodeMappingService;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RelayContextFactory;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.domain.relay.service.RelayBillingService;
import com.tingyao.ai.newapi.domain.relay.service.RelayPostActionService;
import com.tingyao.ai.newapi.domain.relay.service.RelayPrecheckService;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;
import com.tingyao.ai.newapi.domain.relay.service.RelayViolationFeeService;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
@Service
public class GeminiNativeOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(GeminiNativeOrchestrator.class);

    private final RelayContextFactory relayContextFactory;
    private final GeminiNativeAdapter geminiNativeAdapter;
    private final RetryDecisionService retryDecisionService;
    private final RelayBillingService relayBillingService;
    private final RelayPostActionService relayPostActionService;
    private final RelayPrecheckService relayPrecheckService;
    private final RelayViolationFeeService relayViolationFeeService;
    private final RelayUsageAccountingService relayUsageAccountingService;
    private final RelayStreamService relayStreamService;
    private final RelayPerformanceSampler relayPerformanceSampler;
    private final StatusCodeMappingService statusCodeMappingService;
    private final ChannelDisableTrigger channelDisableTrigger;
    private final ChannelAffinityService channelAffinityService;
    private final ChannelAffinityObservationService channelAffinityObservationService;

    public GeminiNativeOrchestrator(RelayContextFactory relayContextFactory,
                                    GeminiNativeAdapter geminiNativeAdapter,
                                    RetryDecisionService retryDecisionService,
                                    RelayBillingService relayBillingService,
                                    RelayPostActionService relayPostActionService,
                                    RelayPrecheckService relayPrecheckService,
                                    RelayViolationFeeService relayViolationFeeService,
                                    RelayUsageAccountingService relayUsageAccountingService,
                                    RelayStreamService relayStreamService,
                                    RelayPerformanceSampler relayPerformanceSampler,
                                    StatusCodeMappingService statusCodeMappingService,
                                    ChannelDisableTrigger channelDisableTrigger,
                                    ChannelAffinityService channelAffinityService,
                                    ChannelAffinityObservationService channelAffinityObservationService) {
        this.relayContextFactory = relayContextFactory;
        this.geminiNativeAdapter = geminiNativeAdapter;
        this.retryDecisionService = retryDecisionService;
        this.relayBillingService = relayBillingService;
        this.relayPostActionService = relayPostActionService;
        this.relayPrecheckService = relayPrecheckService;
        this.relayViolationFeeService = relayViolationFeeService;
        this.relayUsageAccountingService = relayUsageAccountingService;
        this.relayStreamService = relayStreamService;
        this.relayPerformanceSampler = relayPerformanceSampler;
        this.statusCodeMappingService = statusCodeMappingService;
        this.channelDisableTrigger = channelDisableTrigger;
        this.channelAffinityService = channelAffinityService;
        this.channelAffinityObservationService = channelAffinityObservationService;
    }

    public RelayHttpResponse relayGenerateContent(TokenContext tokenContext, GeminiNativeRequest geminiNativeRequest) {
        relayPrecheckService.checkBeforeRelay(tokenContext, geminiNativeRequest.getRelayRequest());

        long startTime = System.currentTimeMillis();
        int retryIndex = 0;
        BusinessException lastFailure = null;
        AutoGroupRetryState autoGroupRetryState = new AutoGroupRetryState();
        ChannelAffinityPreselectResult retainedAffinityPreselect = null;
        RelayContext relayContext = null;
        while (retryDecisionService.canAttemptWithAutoGroup(tokenContext, retryIndex, autoGroupRetryState)) {
            relayContext = buildRetryContext(tokenContext, geminiNativeRequest, retryIndex, autoGroupRetryState);
            if (retryIndex == 0 && relayContext.getAffinityPreselect().isMatched()) {
                retainedAffinityPreselect = relayContext.getAffinityPreselect();
            } else if (retainedAffinityPreselect != null) {
                relayContext = relayContext.withAffinityPreselect(retainedAffinityPreselect);
            }
            BillingSession billingSession = null;
            try {
                billingSession = relayBillingService.reserve(relayContext);
                relayContext.setBillingSession(billingSession);
                RelayHttpResponse relayHttpResponse = geminiNativeAdapter.invokeGenerateContent(relayContext);
                if (relayHttpResponse == null) {
                    throw new BusinessException(ErrorCode.BAD_GATEWAY, "Upstream returned null response");
                }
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
                        "Gemini upstream response is retryable, model={}, channelId={}, status={}, retryIndex={}",
                        relayContext.getRequestModel(),
                        relayContext.getSelectedChannel().getId(),
                        relayHttpResponse.getStatusCode().value(),
                        retryIndex
                );
                refundBillingIfReserved(billingSession);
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
                    // 对齐 Go controller/relay.go:232 processChannelError：非流式终止路径触发自动禁用判定
                    triggerChannelDisableAsync(relayContext, exception);
                    throw exception;
                }
                if (billingSession != null) {
                    recordFailureSafely(relayContext, exception, System.currentTimeMillis() - startTime);
                    refundBillingIfReserved(billingSession);
                }
                log.warn(
                        "Gemini upstream request failed and will retry, model={}, channelId={}, retryIndex={}, reason={}",
                        relayContext.getRequestModel(),
                        relayContext.getSelectedChannel().getId(),
                        retryIndex,
                        exception.getMessage()
                );
            } catch (RuntimeException exception) {
                refundBillingIfReserved(billingSession);
                if (relayContext != null) {
                    recordFailureSafely(
                            relayContext,
                            new BusinessException(ErrorCode.SYSTEM_ERROR, exception.getMessage()),
                            System.currentTimeMillis() - startTime
                    );
                    relayPerformanceSampler.recordNonStream(relayContext, startTime, false, 0L);
                }
                throw exception;
            }
            retryDecisionService.advanceAutoGroupRetry(tokenContext, autoGroupRetryState);
            retryIndex++;
        }
        if (lastFailure != null) {
            throw lastFailure;
        }
        throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini upstream retry attempts exhausted");
    }

    public RelayStreamHttpResponse relayStreamGenerateContent(TokenContext tokenContext, GeminiNativeRequest geminiNativeRequest) {
        relayPrecheckService.checkBeforeRelay(tokenContext, geminiNativeRequest.getRelayRequest());
        long startTime = System.currentTimeMillis();
        RelayContext relayContext = relayContextFactory.build(tokenContext, geminiNativeRequest.getRelayRequest(), 0, null);
        BillingSession billingSession = null;
        try {
            billingSession = relayBillingService.reserve(relayContext);
            relayContext.setBillingSession(billingSession);
            RelayStreamUpstreamResponse upstreamResponse = geminiNativeAdapter.openGenerateContentStream(relayContext);
            RelayStreamHttpResponse relayStreamResponse = relayStreamService.buildStreamResponse(
                    relayContext,
                    upstreamResponse,
                    billingSession,
                    startTime
            );
            return statusCodeMappingService.apply(
                    relayStreamResponse,
                    relayContext.getSelectedChannel().getStatusCodeMapping()
            );
        } catch (BusinessException exception) {
            refundBillingIfReserved(billingSession);
            if (billingSession != null) {
                recordFailureSafely(relayContext, exception, System.currentTimeMillis() - startTime);
            }
            relayPerformanceSampler.recordStream(relayContext, startTime, 0L, false, 0L);
            // 对齐 Go：流式失败同样触发渠道自动禁用判定
            triggerChannelDisableAsync(relayContext, exception);
            throw exception;
        } catch (RuntimeException exception) {
            refundBillingIfReserved(billingSession);
            if (billingSession != null) {
                recordFailureSafely(relayContext, new BusinessException(ErrorCode.SYSTEM_ERROR, exception.getMessage()), System.currentTimeMillis() - startTime);
            }
            relayPerformanceSampler.recordStream(relayContext, startTime, 0L, false, 0L);
            throw exception;
        }
    }

    private void completeBilling(BillingSession billingSession,
                                 RelayHttpResponse relayHttpResponse,
                                 RelayUsageSnapshot usageSnapshot,
                                 RelayContext relayContext) {
        if (isSuccessfulStatus(relayHttpResponse)) {
            int actualQuota = relayBillingService.settle(billingSession, usageSnapshot);
            if (usageSnapshot != null && usageSnapshot.getTotalTokens() > 0) {
                relayUsageAccountingService.recordSettledUsage(relayContext, actualQuota);
            }
            channelAffinityObservationService.observeUsage(relayContext.getAffinityPreselect(), usageSnapshot);
            recordAffinityOnSuccess(relayContext);
            return;
        }
        relayBillingService.refund(billingSession);
        relayViolationFeeService.chargeIfNeeded(relayContext, relayHttpResponse);
    }

    private boolean isSuccessfulStatus(RelayHttpResponse relayHttpResponse) {
        if (relayHttpResponse == null) {
            return false;
        }
        int statusCode = relayHttpResponse.getStatusCode().value();
        return statusCode >= 200 && statusCode < 300;
    }

    /**
     * Gemini native 成功路径对齐 Go middleware/distributor.go 的 RecordChannelAffinity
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

    private void refundBillingIfReserved(BillingSession billingSession) {
        if (billingSession != null) {
            relayBillingService.refund(billingSession);
        }
    }

    private void recordFailureSafely(RelayContext relayContext, BusinessException exception, long latencyMillis) {
        try {
            relayPostActionService.recordFailure(relayContext, exception, latencyMillis);
        } catch (RuntimeException logException) {
            log.warn("Gemini failure log skipped, model={}, channelId={}, reason={}",
                    relayContext.getRequestModel(),
                    relayContext.getSelectedChannel().getId(),
                    logException.getMessage());
        }
    }

    private boolean shouldSkipRetryOnAffinityFailure(RelayContext relayContext) {
        return relayContext != null
                && relayContext.getAffinityPreselect() != null
                && relayContext.getAffinityPreselect().isSkipRetryOnFailure();
    }

    private RelayContext buildRetryContext(TokenContext tokenContext, GeminiNativeRequest request,
                                           int retryIndex, AutoGroupRetryState state) {
        if ("auto".equals(tokenContext.getTokenGroup())) {
            return relayContextFactory.build(tokenContext, request.getRelayRequest(), retryIndex, null, state);
        }
        return relayContextFactory.build(tokenContext, request.getRelayRequest(), retryIndex, null);
    }

    /**
     * 委托 ChannelDisableTrigger 异步执行自动禁用判定
     * 对齐 Go controller/relay.go processChannelError + gopool.Go(DisableChannel)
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
