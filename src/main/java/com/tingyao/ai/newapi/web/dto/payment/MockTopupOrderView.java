package com.tingyao.ai.newapi.web.dto.payment;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public class MockTopupOrderView {

    @JsonProperty("trade_no")
    private final String tradeNo;

    @JsonProperty("mock_session_id")
    private final String mockSessionId;

    private final String status;
    private final BigDecimal money;

    public MockTopupOrderView(String tradeNo, String mockSessionId, String status, BigDecimal money) {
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
