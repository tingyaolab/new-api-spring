package com.tingyao.ai.newapi.web.dto.subscription.plan;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SubscriptionPayRequest {

    /** 购买的套餐 ID */
    @JsonProperty("plan_id")
    private Integer planId;
}
