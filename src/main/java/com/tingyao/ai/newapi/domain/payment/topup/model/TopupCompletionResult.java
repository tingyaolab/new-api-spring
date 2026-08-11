package com.tingyao.ai.newapi.domain.payment.topup.model;

public class TopupCompletionResult {

    private final boolean alreadyCompleted;
    private final int creditedQuota;

    public TopupCompletionResult(boolean alreadyCompleted, int creditedQuota) {
        this.alreadyCompleted = alreadyCompleted;
        this.creditedQuota = creditedQuota;
    }

    public boolean isAlreadyCompleted() {
        return alreadyCompleted;
    }

    public int getCreditedQuota() {
        return creditedQuota;
    }
}
