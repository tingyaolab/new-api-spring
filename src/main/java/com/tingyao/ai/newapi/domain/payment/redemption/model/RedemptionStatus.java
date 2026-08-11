package com.tingyao.ai.newapi.domain.payment.redemption.model;

/** 兑换码状态常量，与 Go 的公共状态值保持一致。 */
public final class RedemptionStatus {

    public static final int ENABLED = 1;
    public static final int DISABLED = 2;
    public static final int USED = 3;

    private RedemptionStatus() {
    }
}
