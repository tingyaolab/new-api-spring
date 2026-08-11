package com.tingyao.ai.newapi.web.dto.subscription.admin;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Getter;
import lombok.Setter;

/** 管理员按用户创建订阅请求。 */
@Getter
@Setter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class UserSubscriptionCreateRequest {

    private Integer planId;
}
