package com.tingyao.ai.newapi.web.dto.payment;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Getter;
import lombok.Setter;

/** Go 普通支付入口的钱包请求。 */
@Getter
@Setter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class TopupPaymentRequest {

    /** 当前展示单位下的充值数量。 */
    private Long amount;

    /** Mock 或易支付支付类型。 */
    private String paymentMethod;
}
