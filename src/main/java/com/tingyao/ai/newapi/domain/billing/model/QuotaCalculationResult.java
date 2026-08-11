package com.tingyao.ai.newapi.domain.billing.model;

/** 同时返回结算额度和可选的饱和审计标记。 */
public class QuotaCalculationResult {

    private final int quota;
    private final QuotaClamp clamp;

    public QuotaCalculationResult(int quota, QuotaClamp clamp) {
        this.quota = quota;
        this.clamp = clamp;
    }

    public int getQuota() {
        return quota;
    }

    public QuotaClamp getClamp() {
        return clamp;
    }
}
