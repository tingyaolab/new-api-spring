package com.tingyao.ai.newapi.domain.payment.epay.model;

import lombok.Getter;

import java.math.BigDecimal;

/** 生成易支付 Purchase 表单所需的业务参数。 */
@Getter
public class EpayPurchaseRequest {

    /** 支付类型。 */
    private final String paymentMethod;

    /** 本地交易号。 */
    private final String tradeNo;

    /** 商品名称。 */
    private final String name;

    /** 支付金额。 */
    private final BigDecimal money;

    /** 异步通知地址。 */
    private final String notifyUrl;

    /** 浏览器同步返回地址。 */
    private final String returnUrl;

    public EpayPurchaseRequest(String paymentMethod,
                               String tradeNo,
                               String name,
                               BigDecimal money,
                               String notifyUrl,
                               String returnUrl) {
        this.paymentMethod = paymentMethod;
        this.tradeNo = tradeNo;
        this.name = name;
        this.money = money;
        this.notifyUrl = notifyUrl;
        this.returnUrl = returnUrl;
    }
}
