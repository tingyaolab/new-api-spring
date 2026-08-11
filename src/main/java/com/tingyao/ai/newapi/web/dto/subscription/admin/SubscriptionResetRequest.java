package com.tingyao.ai.newapi.web.dto.subscription.admin;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Getter;
import lombok.Setter;

/** 管理员手工重置订阅额度请求。 */
@Getter
@Setter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class SubscriptionResetRequest {

    private Integer planId;
    private Boolean advanceResetTime;
}
