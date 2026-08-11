package com.tingyao.ai.newapi.web.dto.subscription.plan;

import lombok.Getter;
import lombok.Setter;

/** Go 管理接口要求套餐字段嵌套在 plan 属性下。 */
@Getter
@Setter
public class SubscriptionPlanUpsertRequest {

    private SubscriptionPlanPayload plan;
}
