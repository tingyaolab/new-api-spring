package com.tingyao.ai.newapi.domain.payment.epay.model;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Getter;
import lombok.Setter;

/** 易支付支付方式配置。 */
@Getter
@Setter
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class EpayPaymentMethod {

    /** 前端展示名称。 */
    private String name;

    /** 前端图标名称或安全图标 URL。 */
    private String icon;

    /** 传给易支付的支付类型。 */
    private String type;

    /** 前端按钮颜色。 */
    private String color;

    /** 该支付方式的最小充值数量。 */
    private Long minTopup;
}
