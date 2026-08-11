package com.tingyao.ai.newapi.web.dto.subscription.plan;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SubscriptionCompletionRequest {

    /** 待完成的模拟订阅订单号 */
    @JsonProperty("trade_no")
    private String tradeNo;
}
