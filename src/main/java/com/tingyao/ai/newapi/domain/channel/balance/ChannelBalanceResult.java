package com.tingyao.ai.newapi.domain.channel.balance;

import java.math.BigDecimal;

/** 渠道余额刷新结果，控制器据此生成 Go 兼容的裸响应。 */
public class ChannelBalanceResult {

    private final boolean success;
    private final BigDecimal balance;
    private final String messageKey;

    private ChannelBalanceResult(boolean success, BigDecimal balance, String messageKey) {
        this.success = success;
        this.balance = balance;
        this.messageKey = messageKey;
    }

    public static ChannelBalanceResult success(BigDecimal balance) {
        return new ChannelBalanceResult(true, balance, null);
    }

    public static ChannelBalanceResult failure(String messageKey) {
        return new ChannelBalanceResult(false, null, messageKey);
    }

    public boolean isSuccess() {
        return success;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public String getMessageKey() {
        return messageKey;
    }
}
