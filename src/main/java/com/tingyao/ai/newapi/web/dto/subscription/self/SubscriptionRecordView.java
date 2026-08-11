package com.tingyao.ai.newapi.web.dto.subscription.self;

public class SubscriptionRecordView {

    private final UserSubscriptionView subscription;

    public SubscriptionRecordView(UserSubscriptionView subscription) {
        this.subscription = subscription;
    }

    public UserSubscriptionView getSubscription() {
        return subscription;
    }
}
