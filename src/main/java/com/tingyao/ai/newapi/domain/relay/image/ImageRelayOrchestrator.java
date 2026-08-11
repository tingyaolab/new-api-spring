package com.tingyao.ai.newapi.domain.relay.image;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.image.dispatch.ImageGenerationRelayDispatcher;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.domain.relay.service.RelayPrecheckService;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityService;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartHttpServletRequest;

/** 编排生图的敏感词检查、调用、结算、日志和渠道故障治理。 */
@Service
public class ImageRelayOrchestrator {

    private final RelayPrecheckService relayPrecheckService;
    private final ImageRelayContextFactory imageRelayContextFactory;
    private final ImageGenerationRelayDispatcher imageGenerationRelayDispatcher;
    private final OpenAiCompatibleAdapter openAiCompatibleAdapter;
    private final ImageRelayBillingService imageRelayBillingService;
    private final ImageRelayUsageExtractor imageRelayUsageExtractor;
    private final ImageRelayLogRecordService imageRelayLogRecordService;
    private final RelayUsageAccountingService relayUsageAccountingService;
    private final ChannelDisableTrigger channelDisableTrigger;
    private final RetryDecisionService retryDecisionService;
    private final ChannelAffinityService channelAffinityService;

    public ImageRelayOrchestrator(RelayPrecheckService relayPrecheckService,
                                  ImageRelayContextFactory imageRelayContextFactory,
                                  ImageGenerationRelayDispatcher imageGenerationRelayDispatcher,
                                  OpenAiCompatibleAdapter openAiCompatibleAdapter,
                                  ImageRelayBillingService imageRelayBillingService,
                                  ImageRelayUsageExtractor imageRelayUsageExtractor,
                                  ImageRelayLogRecordService imageRelayLogRecordService,
                                   RelayUsageAccountingService relayUsageAccountingService,
                                   ChannelDisableTrigger channelDisableTrigger,
                                   RetryDecisionService retryDecisionService,
                                   ChannelAffinityService channelAffinityService) {
        this.relayPrecheckService = relayPrecheckService;
        this.imageRelayContextFactory = imageRelayContextFactory;
        this.imageGenerationRelayDispatcher = imageGenerationRelayDispatcher;
        this.openAiCompatibleAdapter = openAiCompatibleAdapter;
        this.imageRelayBillingService = imageRelayBillingService;
        this.imageRelayUsageExtractor = imageRelayUsageExtractor;
        this.imageRelayLogRecordService = imageRelayLogRecordService;
        this.relayUsageAccountingService = relayUsageAccountingService;
        this.channelDisableTrigger = channelDisableTrigger;
        this.retryDecisionService = retryDecisionService;
        this.channelAffinityService = channelAffinityService;
    }

    public RelayHttpResponse relayImageGeneration(TokenContext tokenContext,
                                                   ValidatedImageRelayRequest validatedRequest) {
        return relayImage(tokenContext, validatedRequest, imageGenerationRelayDispatcher::dispatch);
    }

    public RelayHttpResponse relayImageEdit(TokenContext tokenContext,
                                             ValidatedImageRelayRequest validatedRequest) {
        return relayImage(tokenContext, validatedRequest, openAiCompatibleAdapter::invokeImageEditJson);
    }

    public RelayHttpResponse relayImageEdit(TokenContext tokenContext,
                                             ValidatedImageRelayRequest validatedRequest,
                                             MultipartHttpServletRequest multipartRequest) {
        return relayImage(tokenContext, validatedRequest,
                imageRelayContext -> openAiCompatibleAdapter.invokeImageEditMultipart(imageRelayContext, multipartRequest));
    }

    private RelayHttpResponse relayImage(TokenContext tokenContext,
                                          ValidatedImageRelayRequest validatedRequest,
                                          java.util.function.Function<ImageRelayContext, RelayHttpResponse> upstreamInvoker) {
        long startTime = System.currentTimeMillis();
        // 在选路和预扣前完成敏感词检查，失败请求不产生渠道副作用。
        relayPrecheckService.checkImagePrompt(
                tokenContext,
                validatedRequest.getRequest().getModel(),
                validatedRequest.getRequest().getPrompt()
        );
        int retryIndex = 0;
        AutoGroupRetryState retryState = new AutoGroupRetryState();
        BillingSession retainedBillingSession = null;
        while (retryDecisionService.canAttemptWithAutoGroup(tokenContext, retryIndex, retryState)) {
            ImageRelayContext imageRelayContext = imageRelayContextFactory.build(tokenContext, validatedRequest, retryIndex, retryState);
            BillingSession billingSession = retainedBillingSession;
            if (billingSession == null || retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                billingSession = imageRelayBillingService.reserve(imageRelayContext);
                if (!retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    retainedBillingSession = billingSession;
                }
            }
            imageRelayContext.setBillingSession(billingSession);
            try {
            RelayHttpResponse relayHttpResponse = upstreamInvoker.apply(imageRelayContext);
            if (retryDecisionService.shouldRetry(relayHttpResponse.getStatusCode().value(), null,
                    tokenContext.getSpecificChannelId() != null, retryIndex,
                    retryDecisionService.allowsCrossGroupRetry(tokenContext),
                    imageRelayContext.getAffinityPreselect().isSkipRetryOnFailure())) {
                imageRelayLogRecordService.recordError(
                        imageRelayContext,
                        relayHttpResponse.getStatusCode().value(),
                        "Image upstream returned status " + relayHttpResponse.getStatusCode().value(),
                        System.currentTimeMillis() - startTime
                );
                triggerChannelDisableOnUpstreamStatus(imageRelayContext, relayHttpResponse);
                if (retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    imageRelayBillingService.refund(billingSession);
                }
                retryDecisionService.advanceAutoGroupRetry(tokenContext, retryState);
                retryIndex++;
                continue;
            }
            if (!isSuccessfulStatus(relayHttpResponse)) {
                imageRelayBillingService.refund(billingSession);
                imageRelayLogRecordService.recordError(imageRelayContext, relayHttpResponse.getStatusCode().value(),
                        "Image upstream returned status " + relayHttpResponse.getStatusCode().value(),
                        System.currentTimeMillis() - startTime);
                triggerChannelDisableOnUpstreamStatus(imageRelayContext, relayHttpResponse);
                return relayHttpResponse;
            }
            ImageRelayUsageSnapshot usageSnapshot = imageRelayUsageExtractor.extract(imageRelayContext, relayHttpResponse);
            int actualQuota = imageRelayBillingService.settle(billingSession, imageRelayContext, usageSnapshot);
            relayUsageAccountingService.recordSettledUsage(imageRelayContext, actualQuota);
            imageRelayLogRecordService.recordConsume(
                    imageRelayContext,
                    usageSnapshot,
                    actualQuota,
                    System.currentTimeMillis() - startTime
            );
            recordAffinityOnSuccess(imageRelayContext);
            return relayHttpResponse;
        } catch (BusinessException exception) {
            imageRelayLogRecordService.recordError(
                    imageRelayContext,
                    0,
                    exception.getMessage(),
                    System.currentTimeMillis() - startTime
            );
            triggerChannelDisableOnException(imageRelayContext, exception);
            if (retryDecisionService.shouldRetry(null, exception, tokenContext.getSpecificChannelId() != null,
                    retryIndex, retryDecisionService.allowsCrossGroupRetry(tokenContext),
                    imageRelayContext.getAffinityPreselect().isSkipRetryOnFailure())) {
                if (retryDecisionService.allowsCrossGroupRetry(tokenContext)) {
                    imageRelayBillingService.refund(billingSession);
                }
                retryDecisionService.advanceAutoGroupRetry(tokenContext, retryState);
                retryIndex++;
                continue;
            }
            imageRelayBillingService.refund(billingSession);
            throw exception;
        }
        }
        if (retainedBillingSession != null) {
            imageRelayBillingService.refund(retainedBillingSession);
        }
        throw new BusinessException(com.tingyao.ai.newapi.common.error.ErrorCode.BAD_GATEWAY,
                "Image upstream retry attempts exhausted");
    }

    private boolean isSuccessfulStatus(RelayHttpResponse relayHttpResponse) {
        int statusCode = relayHttpResponse.getStatusCode().value();
        return statusCode >= 200 && statusCode < 300;
    }

    private void recordAffinityOnSuccess(ImageRelayContext context) {
        if (channelAffinityService != null && context.getSelectedChannel().getId() != null) {
            channelAffinityService.recordSuccess(context.getAffinityPreselect(), context.getSelectedChannel().getId());
        }
    }

    private void triggerChannelDisableOnUpstreamStatus(ImageRelayContext imageRelayContext,
                                                       RelayHttpResponse relayHttpResponse) {
        channelDisableTrigger.triggerAsyncOnUpstreamStatus(
                imageRelayContext.getSelectedChannel(),
                imageRelayContext.isMultiKey(),
                imageRelayContext.getUsingKey(),
                relayHttpResponse.getStatusCode().value(),
                relayHttpResponse.getBody()
        );
    }

    private void triggerChannelDisableOnException(ImageRelayContext imageRelayContext, RuntimeException exception) {
        channelDisableTrigger.triggerAsync(
                imageRelayContext.getSelectedChannel(),
                imageRelayContext.isMultiKey(),
                imageRelayContext.getUsingKey(),
                exception
        );
    }
}
