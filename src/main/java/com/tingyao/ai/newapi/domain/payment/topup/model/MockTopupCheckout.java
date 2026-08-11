package com.tingyao.ai.newapi.domain.payment.topup.model;

import java.math.BigDecimal;

/** 本地模拟结账页可展示的订单快照。 */
public class MockTopupCheckout {

    /** 结账页只展示已持久化的订单快照。 */
    private final String tradeNo;
    private final BigDecimal money;
    private final String status;

    public MockTopupCheckout(String tradeNo, BigDecimal money, String status) {
        this.tradeNo = tradeNo;
        this.money = money;
        this.status = status;
    }

    public String getTradeNo() {
        return tradeNo;
    }

    public BigDecimal getMoney() {
        return money;
    }

    public String getStatus() {
        return status;
    }
}
