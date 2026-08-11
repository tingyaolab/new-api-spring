package com.tingyao.ai.newapi.web.dto.subscription.plan;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SubscriptionPlanStatusRequest {

    /** 必填；缺失时按 Go 返回参数错误。 */
    private Boolean enabled;
}
