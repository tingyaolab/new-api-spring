package com.tingyao.ai.newapi.domain.payment.topup.model;

import java.math.BigDecimal;

public class TopupPricing {

    private final long normalizedAmount;
    private final BigDecimal money;

    public TopupPricing(long normalizedAmount, BigDecimal money) {
        this.normalizedAmount = normalizedAmount;
        this.money = money;
    }

    public long getNormalizedAmount() {
        return normalizedAmount;
    }

    public BigDecimal getMoney() {
        return money;
    }
}
