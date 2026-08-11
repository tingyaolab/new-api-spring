package com.tingyao.ai.newapi.domain.payment.redemption.model;

/** 主事务成功后供日志步骤使用的兑换结果。 */
public class RedemptionRedeemResult {

    private final Integer redemptionId;
    private final int quota;

    public RedemptionRedeemResult(Integer redemptionId, int quota) {
        this.redemptionId = redemptionId;
        this.quota = quota;
    }

    public Integer getRedemptionId() {
        return redemptionId;
    }

    public int getQuota() {
        return quota;
    }
}
