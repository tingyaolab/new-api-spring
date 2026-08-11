package com.tingyao.ai.newapi.web.dto.subscription.self;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class SubscriptionSelfView {

    @JsonProperty("billing_preference")
    private final String billingPreference;

    private final List<SubscriptionRecordView> subscriptions;

    @JsonProperty("all_subscriptions")
    private final List<SubscriptionRecordView> allSubscriptions;

    public SubscriptionSelfView(String billingPreference,
                                List<SubscriptionRecordView> subscriptions,
                                List<SubscriptionRecordView> allSubscriptions) {
        this.billingPreference = billingPreference;
        this.subscriptions = subscriptions;
        this.allSubscriptions = allSubscriptions;
    }

    public String getBillingPreference() {
        return billingPreference;
    }

    public List<SubscriptionRecordView> getSubscriptions() {
        return subscriptions;
    }

    public List<SubscriptionRecordView> getAllSubscriptions() {
        return allSubscriptions;
    }
}
