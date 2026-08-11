package com.tingyao.ai.newapi.domain.payment.topup.model;

public enum TopupOrderStatus {
    PENDING("pending"),
    SUCCESS("success"),
    FAILED("failed"),
    EXPIRED("expired");

    private final String value;

    TopupOrderStatus(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
