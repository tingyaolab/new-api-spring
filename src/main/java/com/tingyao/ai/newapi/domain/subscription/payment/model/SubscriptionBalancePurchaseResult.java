package com.tingyao.ai.newapi.domain.subscription.payment.model;

import java.math.BigDecimal;

/** 余额购买提交后的日志快照。 */
public class SubscriptionBalancePurchaseResult {

    private final Integer userId;
    private final String planTitle;
    private final BigDecimal money;
    private final int chargedQuota;

    public SubscriptionBalancePurchaseResult(Integer userId,
                                             String planTitle,
                                             BigDecimal money,
                                             int chargedQuota) {
        this.userId = userId;
        this.planTitle = planTitle;
        this.money = money;
        this.chargedQuota = chargedQuota;
    }

    public Integer getUserId() {
        return userId;
    }

    public String getPlanTitle() {
        return planTitle;
    }

    public BigDecimal getMoney() {
        return money;
    }

    public int getChargedQuota() {
        return chargedQuota;
    }
}
