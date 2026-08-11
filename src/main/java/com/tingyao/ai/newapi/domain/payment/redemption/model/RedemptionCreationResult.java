package com.tingyao.ai.newapi.domain.payment.redemption.model;

import java.util.List;

/** 批量创建兑换码后的结果，失败时保留已创建的密钥。 */
public class RedemptionCreationResult {

    private final boolean successful;
    private final List<String> keys;

    public RedemptionCreationResult(boolean successful, List<String> keys) {
        this.successful = successful;
        this.keys = keys;
    }

    public boolean isSuccessful() {
        return successful;
    }

    public List<String> getKeys() {
        return keys;
    }
}
