package com.tingyao.ai.newapi.web.dto.subscription.admin;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Getter;
import lombok.Setter;

/** 管理员历史兼容订阅绑定请求。 */
@Getter
@Setter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class SubscriptionBindRequest {

    private Integer userId;
    private Integer planId;
}
