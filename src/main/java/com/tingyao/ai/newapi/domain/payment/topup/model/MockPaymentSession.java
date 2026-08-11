package com.tingyao.ai.newapi.domain.payment.topup.model;

public class MockPaymentSession {

    private final String tradeNo;
    private final String sessionId;

    public MockPaymentSession(String tradeNo, String sessionId) {
        this.tradeNo = tradeNo;
        this.sessionId = sessionId;
    }

    public String getTradeNo() {
        return tradeNo;
    }

    public String getSessionId() {
        return sessionId;
    }
}
