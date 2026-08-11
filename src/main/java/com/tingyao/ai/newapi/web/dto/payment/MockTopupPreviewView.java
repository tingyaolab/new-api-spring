package com.tingyao.ai.newapi.web.dto.payment;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public class MockTopupPreviewView {

    private final Long amount;

    @JsonProperty("normalized_amount")
    private final Long normalizedAmount;

    private final BigDecimal money;

    public MockTopupPreviewView(Long amount, Long normalizedAmount, BigDecimal money) {
        this.amount = amount;
        this.normalizedAmount = normalizedAmount;
        this.money = money;
    }

    public Long getAmount() {
        return amount;
    }

    public Long getNormalizedAmount() {
        return normalizedAmount;
    }

    public BigDecimal getMoney() {
        return money;
    }
}
