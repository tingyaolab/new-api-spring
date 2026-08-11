package com.tingyao.ai.newapi.web.dto.subscription.plan;

import com.fasterxml.jackson.annotation.JsonProperty;

public class SubscriptionCompletionView {

    @JsonProperty("already_completed")
    private final boolean alreadyCompleted;

    @JsonProperty("user_subscription_id")
    private final Integer userSubscriptionId;

    public SubscriptionCompletionView(boolean alreadyCompleted, Integer userSubscriptionId) {
        this.alreadyCompleted = alreadyCompleted;
        this.userSubscriptionId = userSubscriptionId;
    }

    public boolean isAlreadyCompleted() {
        return alreadyCompleted;
    }

    public Integer getUserSubscriptionId() {
        return userSubscriptionId;
    }
}
