package com.tingyao.ai.newapi.domain.relay.audio;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayContext;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartHttpServletRequest;
@Service
public class AudioRelayOrchestrator {

    private final AudioRelayContextFactory audioRelayContextFactory;
    private final OpenAiCompatibleAdapter openAiCompatibleAdapter;
    private final AudioRelayBillingService audioRelayBillingService;
    private final AudioRelayUsageExtractor audioRelayUsageExtractor;
    private final AudioRelayUsageCalculator audioRelayUsageCalculator;
    private final AudioRelayLogRecordService audioRelayLogRecordService;
    private final RelayUsageAccountingService relayUsageAccountingService;
    private final ChannelDisableTrigger channelDisableTrigger;
    private final RetryDecisionService retryDecisionService;
    private final ChannelAffinityService channelAffinityService;

    @Autowired
    public AudioRelayOrchestrator(AudioRelayContextFactory audioRelayContextFactory,
                                  OpenAiCompatibleAdapter openAiCompatibleAdapter,
                                  AudioRelayBillingService audioRelayBillingService,
                                  AudioRelayUsageExtractor audioRelayUsageExtractor,
                                  AudioRelayUsageCalculator audioRelayUsageCalculator,
                                   AudioRelayLogRecordService audioRelayLogRecordService,
                                   RelayUsageAccountingService relayUsageAccountingService,
                                   ChannelDisableTrigger channelDisableTrigger,
                                   RetryDecisionService retryDecisionService,
                                   ChannelAffinityService channelAffinityService) {
        this.audioRelayContextFactory = audioRelayContextFactory;
        this.openAiCompatibleAdapter = openAiCompatibleAdapter;
        this.audioRelayBillingService = audioRelayBillingService;
        this.audioRelayUsageExtractor = audioRelayUsageExtractor;
        this.audioRelayUsageCalculator = audioRelayUsageCalculator;
        this.audioRelayLogRecordService = audioRelayLogRecordService;
        this.relayUsageAccountingService = relayUsageAccountingService;
        this.channelDisableTrigger = channelDisableTrigger;
        this.retryDecisionService = retryDecisionService;
        this.channelAffinityService = channelAffinityService;
    }

    /** 保留既有单元测试和非 Spring 构造入口的默认重试规则。 */
    public AudioRelayOrchestrator(AudioRelayContextFactory audioRelayContextFactory,
                                  OpenAiCompatibleAdapter openAiCompatibleAdapter,
                                  AudioRelayBillingService audioRelayBillingService,
                                  AudioRelayUsageExtractor audioRelayUsageExtractor,
                                  AudioRelayUsageCalculator audioRelayUsageCalculator,
                                  AudioRelayLogRecordService audioRelayLogRecordService,
                                  RelayUsageAccountingService relayUsageAccountingService,
                                  ChannelDisableTrigger channelDisableTrigger) {
        this(audioRelayContextFactory, openAiCompatibleAdapter, audioRelayBillingService, audioRelayUsageExtractor,
                audioRelayUsageCalculator, audioRelayLogRecordService, relayUsageAccountingService,
                channelDisableTrigger, new RetryDecisionService(), null);
    }

    public RelayHttpResponse relayMultipart(TokenContext tokenContext,
                                            ValidatedAudioRelayRequest validatedRequest,
                                            MultipartHttpServletRequest request) {
        long startTime = System.currentTimeMillis();
        AudioRelayUsageSnapshot requestUsageSnapshot = audioRelayUsageCalculator.estimateMultipartRequest(request);
        int retryIndex = 0;
        AutoGroupRetryState retryState = new AutoGroupRetryState();
        BillingSession retainedBillingSession = null;
        while (retryDecisionService.canAttemptWithAutoGroup(tokenContext, retryIndex, retryState)) {
            AudioRelayContext audioRelayContext = audioRelayContextFactory.build(tokenContext, validatedRequest, retryIndex, retryState);
            BillingSession billingSession = retainedBillingSession;
            if (billingSession == null || retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                billingSession = audioRelayBillingService.reserve(audioRelayContext, requestUsageSnapshot);
                if (!retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    retainedBillingSession = billingSession;
                }
            }
            audioRelayContext.setBillingSession(billingSession);
            try {
            RelayHttpResponse relayHttpResponse = openAiCompatibleAdapter.invokeAudioMultipart(audioRelayContext, request);
            if (retryDecisionService.shouldRetry(relayHttpResponse.getStatusCode().value(), null,
                    tokenContext.getSpecificChannelId() != null, retryIndex,
                    retryDecisionService.allowsCrossGroupRetry(tokenContext), shouldSkipRetryOnAffinityFailure(audioRelayContext))) {
                audioRelayLogRecordService.recordError(
                        audioRelayContext,
                        relayHttpResponse.getStatusCode().value(),
                        relayHttpResponse.getBody(),
                        System.currentTimeMillis() - startTime
                );
                // 对齐 Go controller/relay.go:232：上游非 2xx 也进入渠道自动禁用判定
                triggerChannelDisableOnUpstreamStatus(audioRelayContext, relayHttpResponse);
                if (retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    audioRelayBillingService.refund(billingSession);
                }
                retryDecisionService.advanceAutoGroupRetry(tokenContext, retryState);
                retryIndex++;
                continue;
            }
            if (!isSuccessfulStatus(relayHttpResponse)) {
                audioRelayBillingService.refund(billingSession);
                audioRelayLogRecordService.recordError(audioRelayContext, relayHttpResponse.getStatusCode().value(),
                        relayHttpResponse.getBody(), System.currentTimeMillis() - startTime);
                triggerChannelDisableOnUpstreamStatus(audioRelayContext, relayHttpResponse);
                return relayHttpResponse;
            }
            AudioRelayUsageSnapshot usageSnapshot = audioRelayUsageCalculator.resolveMultipartUsage(
                    audioRelayUsageExtractor.extract(relayHttpResponse), requestUsageSnapshot);
            int actualQuota = audioRelayBillingService.settle(billingSession, usageSnapshot);
            if (usageSnapshot.hasBillableTokens()) {
                relayUsageAccountingService.recordSettledUsage(audioRelayContext, actualQuota);
            }
            audioRelayLogRecordService.recordConsume(
                    audioRelayContext,
                    usageSnapshot,
                    actualQuota,
                    System.currentTimeMillis() - startTime
            );
            return relayHttpResponse;
        } catch (BusinessException exception) {
            audioRelayLogRecordService.recordError(
                    audioRelayContext,
                    0,
                    exception.getMessage(),
                    System.currentTimeMillis() - startTime
            );
            // 对齐 Go：异常路径同样触发渠道自动禁用判定
            triggerChannelDisableOnException(audioRelayContext, exception);
            if (retryDecisionService.shouldRetry(null, exception, tokenContext.getSpecificChannelId() != null,
                    retryIndex, retryDecisionService.allowsCrossGroupRetry(tokenContext))) {
                if (retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    audioRelayBillingService.refund(billingSession);
                }
                retryDecisionService.advanceAutoGroupRetry(tokenContext, retryState);
                retryIndex++;
                continue;
            }
            audioRelayBillingService.refund(billingSession);
            throw exception;
        }
        }
        if (retainedBillingSession != null) {
            audioRelayBillingService.refund(retainedBillingSession);
        }
        throw new BusinessException(com.tingyao.ai.newapi.common.error.ErrorCode.BAD_GATEWAY,
                "Audio upstream retry attempts exhausted");
    }

    public RelayHttpResponse relaySpeech(TokenContext tokenContext, ValidatedAudioRelayRequest validatedRequest) {
        long startTime = System.currentTimeMillis();
        AudioRelayUsageSnapshot requestUsageSnapshot = audioRelayUsageCalculator.estimateSpeechRequest(validatedRequest);
        int retryIndex = 0;
        AutoGroupRetryState retryState = new AutoGroupRetryState();
        BillingSession retainedBillingSession = null;
        while (retryDecisionService.canAttemptWithAutoGroup(tokenContext, retryIndex, retryState)) {
            AudioRelayContext audioRelayContext = audioRelayContextFactory.build(tokenContext, validatedRequest, retryIndex, retryState);
            BillingSession billingSession = retainedBillingSession;
            if (billingSession == null || retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                billingSession = audioRelayBillingService.reserve(audioRelayContext, requestUsageSnapshot);
                if (!retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    retainedBillingSession = billingSession;
                }
            }
            audioRelayContext.setBillingSession(billingSession);
            try {
            RelayHttpResponse relayHttpResponse = openAiCompatibleAdapter.invokeAudioSpeech(audioRelayContext);
            if (retryDecisionService.shouldRetry(relayHttpResponse.getStatusCode().value(), null,
                    tokenContext.getSpecificChannelId() != null, retryIndex,
                    retryDecisionService.allowsCrossGroupRetry(tokenContext))) {
                audioRelayLogRecordService.recordError(
                        audioRelayContext,
                        relayHttpResponse.getStatusCode().value(),
                        relayHttpResponse.getBody(),
                        System.currentTimeMillis() - startTime
                );
                triggerChannelDisableOnUpstreamStatus(audioRelayContext, relayHttpResponse);
                if (retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    audioRelayBillingService.refund(billingSession);
                }
                retryDecisionService.advanceAutoGroupRetry(tokenContext, retryState);
                retryIndex++;
                continue;
            }
            if (!isSuccessfulStatus(relayHttpResponse)) {
                audioRelayBillingService.refund(billingSession);
                audioRelayLogRecordService.recordError(audioRelayContext, relayHttpResponse.getStatusCode().value(),
                        relayHttpResponse.getBody(), System.currentTimeMillis() - startTime);
                triggerChannelDisableOnUpstreamStatus(audioRelayContext, relayHttpResponse);
                return relayHttpResponse;
            }
            AudioRelayUsageSnapshot usageSnapshot = audioRelayUsageCalculator.resolveSpeechUsage(
                    validatedRequest,
                    relayHttpResponse.getBodyBytes()
            );
            int actualQuota = audioRelayBillingService.settle(billingSession, usageSnapshot);
            relayUsageAccountingService.recordSettledUsage(audioRelayContext, actualQuota);
            audioRelayLogRecordService.recordConsume(
                    audioRelayContext,
                    usageSnapshot,
                    actualQuota,
                    System.currentTimeMillis() - startTime
            );
            return relayHttpResponse;
        } catch (BusinessException exception) {
            audioRelayLogRecordService.recordError(
                    audioRelayContext,
                    0,
                    exception.getMessage(),
                    System.currentTimeMillis() - startTime
            );
            recordAffinityOnSuccess(audioRelayContext);
            triggerChannelDisableOnException(audioRelayContext, exception);
            if (retryDecisionService.shouldRetry(null, exception, tokenContext.getSpecificChannelId() != null,
                    retryIndex, retryDecisionService.allowsCrossGroupRetry(tokenContext), shouldSkipRetryOnAffinityFailure(audioRelayContext))) {
                if (retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    audioRelayBillingService.refund(billingSession);
                }
                retryDecisionService.advanceAutoGroupRetry(tokenContext, retryState);
                retryIndex++;
                continue;
            }
            audioRelayBillingService.refund(billingSession);
            throw exception;
        }
        }
        if (retainedBillingSession != null) {
            audioRelayBillingService.refund(retainedBillingSession);
        }
        throw new BusinessException(com.tingyao.ai.newapi.common.error.ErrorCode.BAD_GATEWAY,
                "Audio upstream retry attempts exhausted");
    }

    private boolean shouldSkipRetryOnAffinityFailure(AudioRelayContext context) {
        return context.getAffinityPreselect().isSkipRetryOnFailure();
    }

    private void recordAffinityOnSuccess(AudioRelayContext context) {
        if (channelAffinityService != null && context.getSelectedChannel().getId() != null) {
            channelAffinityService.recordSuccess(context.getAffinityPreselect(), context.getSelectedChannel().getId());
        }
    }

    private boolean isSuccessfulStatus(RelayHttpResponse relayHttpResponse) {
        int statusCode = relayHttpResponse.getStatusCode().value();
        return statusCode >= 200 && statusCode < 300;
    }

    /**
     * 上游非 2xx 触发渠道自动禁用判定
     * Audio orchestrator 不承载 multi-key 分支治理，multiKey 传 false 走整通道禁用路径
     */
    private void triggerChannelDisableOnUpstreamStatus(AudioRelayContext audioRelayContext,
                                                       RelayHttpResponse relayHttpResponse) {
        if (audioRelayContext == null || audioRelayContext.getSelectedChannel() == null) {
            return;
        }
        channelDisableTrigger.triggerAsyncOnUpstreamStatus(
                audioRelayContext.getSelectedChannel(),
                audioRelayContext.isMultiKey(),
                audioRelayContext.getUsingKey(),
                relayHttpResponse.getStatusCode().value(),
                relayHttpResponse.getBody()
        );
    }

    private void triggerChannelDisableOnException(AudioRelayContext audioRelayContext,
                                                  RuntimeException exception) {
        if (audioRelayContext == null || audioRelayContext.getSelectedChannel() == null) {
            return;
        }
        channelDisableTrigger.triggerAsync(
                audioRelayContext.getSelectedChannel(),
                audioRelayContext.isMultiKey(),
                audioRelayContext.getUsingKey(),
                exception
        );
    }
}

