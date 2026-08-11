package com.tingyao.ai.newapi.domain.subscription;

public class SubscriptionPreConsumeResult {

    private final Integer userSubscriptionId;
    private final long preConsumed;
    private final long amountTotal;
    private final long amountUsedAfter;
    private final Integer planId;
    private final String planTitle;

    public SubscriptionPreConsumeResult(Integer userSubscriptionId,
                                        long preConsumed,
                                        long amountTotal,
                                        long amountUsedAfter,
                                        Integer planId,
                                        String planTitle) {
        this.userSubscriptionId = userSubscriptionId;
        this.preConsumed = preConsumed;
        this.amountTotal = amountTotal;
        this.amountUsedAfter = amountUsedAfter;
        this.planId = planId;
        this.planTitle = planTitle;
    }

    public Integer getUserSubscriptionId() {
        return userSubscriptionId;
    }

    public long getPreConsumed() {
        return preConsumed;
    }

    public long getAmountTotal() {
        return amountTotal;
    }

    public long getAmountUsedAfter() {
        return amountUsedAfter;
    }

    public Integer getPlanId() {
        return planId;
    }

    public String getPlanTitle() {
        return planTitle;
    }
}
