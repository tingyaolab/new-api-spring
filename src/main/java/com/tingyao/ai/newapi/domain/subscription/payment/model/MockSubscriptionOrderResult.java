package com.tingyao.ai.newapi.domain.subscription.payment.model;

import java.math.BigDecimal;

public class MockSubscriptionOrderResult {

    private final String tradeNo;
    private final String mockSessionId;
    private final String status;
    private final BigDecimal money;

    public MockSubscriptionOrderResult(String tradeNo, String mockSessionId, String status, BigDecimal money) {
        this.tradeNo = tradeNo;
        this.mockSessionId = mockSessionId;
        this.status = status;
        this.money = money;
    }

    public String getTradeNo() {
        return tradeNo;
    }

    public String getMockSessionId() {
        return mockSessionId;
    }

    public String getStatus() {
        return status;
    }

    public BigDecimal getMoney() {
        return money;
    }
}
