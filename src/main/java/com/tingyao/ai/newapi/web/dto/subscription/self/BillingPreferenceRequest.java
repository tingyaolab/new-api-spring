package com.tingyao.ai.newapi.web.dto.subscription.self;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class BillingPreferenceRequest {

    @JsonProperty("billing_preference")
    private String billingPreference;
}
