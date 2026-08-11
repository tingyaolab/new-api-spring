package com.tingyao.ai.newapi.web.dto.payment;

import com.fasterxml.jackson.annotation.JsonProperty;

public class TopupCompletionView {

    @JsonProperty("already_completed")
    private final boolean alreadyCompleted;

    @JsonProperty("credited_quota")
    private final int creditedQuota;

    public TopupCompletionView(boolean alreadyCompleted, int creditedQuota) {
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
