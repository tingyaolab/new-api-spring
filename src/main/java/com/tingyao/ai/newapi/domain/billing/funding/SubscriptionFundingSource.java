package com.tingyao.ai.newapi.domain.billing.funding;

import com.tingyao.ai.newapi.domain.subscription.SubscriptionFundingService;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionPreConsumeResult;

public class SubscriptionFundingSource implements FundingSource {

    public static final String SOURCE = "subscription";

    private final SubscriptionFundingService subscriptionFundingService;
    private final String requestId;
    private final Integer userId;
    private final String modelName;
    private final int requestedAmount;
    private SubscriptionPreConsumeResult preConsumeResult;

    public SubscriptionFundingSource(SubscriptionFundingService subscriptionFundingService,
                                     String requestId,
                                     Integer userId,
                                     String modelName,
                                     int requestedAmount) {
        this.subscriptionFundingService = subscriptionFundingService;
        this.requestId = requestId;
        this.userId = userId;
        this.modelName = modelName;
        this.requestedAmount = requestedAmount;
    }

    @Override
    public String source() {
        return SOURCE;
    }

    @Override
    public void preConsume(int amount) {
        long subscriptionAmount = Math.max(requestedAmount, 1);
        preConsumeResult = subscriptionFundingService.preConsumeUserSubscription(
                requestId,
                userId,
                modelName,
                subscriptionAmount
        );
    }

    @Override
    public int preConsumedAmount() {
        if (preConsumeResult == null) {
            return 0;
        }
        long preConsumed = preConsumeResult.getPreConsumed();
        if (preConsumed > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) preConsumed;
    }

    @Override
    public void settle(int delta) {
        if (delta == 0 || preConsumeResult == null) {
            return;
        }
        subscriptionFundingService.postConsumeUserSubscriptionDelta(preConsumeResult.getUserSubscriptionId(), delta);
    }

    @Override
    public void refund() {
        RuntimeException lastFailure = null;
        for (int retryIndex = 0; retryIndex < 3; retryIndex++) {
            try {
                subscriptionFundingService.refundSubscriptionPreConsume(requestId);
                return;
            } catch (RuntimeException exception) {
                lastFailure = exception;
                sleepBeforeRetry(retryIndex);
            }
        }
        throw lastFailure;
    }

    public SubscriptionPreConsumeResult getPreConsumeResult() {
        return preConsumeResult;
    }

    private void sleepBeforeRetry(int retryIndex) {
        try {
            Thread.sleep(200L * (retryIndex + 1));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Subscription refund retry was interrupted", exception);
        }
    }
}
