package com.tingyao.ai.newapi.web.dto.subscription.self;

import com.fasterxml.jackson.annotation.JsonProperty;

public class BillingPreferenceView {

    @JsonProperty("billing_preference")
    private final String billingPreference;

    public BillingPreferenceView(String billingPreference) {
        this.billingPreference = billingPreference;
    }

    public String getBillingPreference() {
        return billingPreference;
    }
}
