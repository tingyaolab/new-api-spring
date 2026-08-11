package com.tingyao.ai.newapi.domain.subscription.payment.model;

import java.math.BigDecimal;

/** 模拟订阅订单完成后的事务结果。 */
public class SubscriptionCompletionResult {

    private final boolean alreadyCompleted;
    private final Integer userSubscriptionId;
    private final Integer userId;
    private final String planTitle;
    private final BigDecimal money;
    private final String paymentMethod;

    public SubscriptionCompletionResult(boolean alreadyCompleted,
                                        Integer userSubscriptionId,
                                        Integer userId,
                                        String planTitle,
                                        BigDecimal money,
                                        String paymentMethod) {
        this.alreadyCompleted = alreadyCompleted;
        this.userSubscriptionId = userSubscriptionId;
        this.userId = userId;
        this.planTitle = planTitle;
        this.money = money;
        this.paymentMethod = paymentMethod;
    }

    public boolean isAlreadyCompleted() {
        return alreadyCompleted;
    }

    public Integer getUserSubscriptionId() {
        return userSubscriptionId;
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

    public String getPaymentMethod() {
        return paymentMethod;
    }
}
