package com.tingyao.ai.newapi.web.dto.subscription.plan;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Getter;
import lombok.Setter;

/** Epay 订阅支付请求。 */
@Getter
@Setter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class EpaySubscriptionPayRequest {

    /** 套餐 ID。 */
    private Integer planId;

    /** Epay 支付类型。 */
    private String paymentMethod;
}
