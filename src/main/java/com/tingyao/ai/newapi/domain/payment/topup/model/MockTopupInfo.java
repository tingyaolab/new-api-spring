package com.tingyao.ai.newapi.domain.payment.topup.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 兼容 Go 钱包前端的充值配置信息。 */
public class MockTopupInfo {

    /** 普通支付入口与 Stripe 入口开关。 */
    private final boolean enableOnlineTopup;
    private final boolean enableStripeTopup;

    /** 前端普通支付选择器使用的方法列表。 */
    private final List<MockTopupPaymentMethod> payMethods;

    /** 当前展示单位下的最小金额和预设档位。 */
    private final long minTopup;
    private final long stripeMinTopup;
    private final List<Long> amountOptions;
    private final Map<Long, BigDecimal> discount;

    /** 其他真实网关当前保持关闭。 */
    private final boolean enableCreemTopup;
    private final boolean enableWaffoTopup;
    private final boolean enableWaffoPancakeTopup;

    /** 合规状态同时控制兑换码入口的显示。 */
    private final boolean enableRedemption;
    private final boolean paymentComplianceConfirmed;
    private final String paymentComplianceTermsVersion;

    public MockTopupInfo(boolean enableOnlineTopup,
                         boolean enableStripeTopup,
                         List<MockTopupPaymentMethod> payMethods,
                         long minTopup,
                         long stripeMinTopup,
                         List<Long> amountOptions,
                         Map<Long, BigDecimal> discount,
                         boolean enableCreemTopup,
                         boolean enableWaffoTopup,
                         boolean enableWaffoPancakeTopup,
                         boolean enableRedemption,
                         boolean paymentComplianceConfirmed,
                         String paymentComplianceTermsVersion) {
        this.enableOnlineTopup = enableOnlineTopup;
        this.enableStripeTopup = enableStripeTopup;
        this.payMethods = payMethods;
        this.minTopup = minTopup;
        this.stripeMinTopup = stripeMinTopup;
        this.amountOptions = amountOptions;
        this.discount = discount;
        this.enableCreemTopup = enableCreemTopup;
        this.enableWaffoTopup = enableWaffoTopup;
        this.enableWaffoPancakeTopup = enableWaffoPancakeTopup;
        this.enableRedemption = enableRedemption;
        this.paymentComplianceConfirmed = paymentComplianceConfirmed;
        this.paymentComplianceTermsVersion = paymentComplianceTermsVersion;
    }

    public boolean isEnableOnlineTopup() {
        return enableOnlineTopup;
    }

    public boolean isEnableStripeTopup() {
        return enableStripeTopup;
    }

    public List<MockTopupPaymentMethod> getPayMethods() {
        return payMethods;
    }

    public long getMinTopup() {
        return minTopup;
    }

    public long getStripeMinTopup() {
        return stripeMinTopup;
    }

    public List<Long> getAmountOptions() {
        return amountOptions;
    }

    public Map<Long, BigDecimal> getDiscount() {
        return discount;
    }

    public boolean isEnableCreemTopup() {
        return enableCreemTopup;
    }

    public boolean isEnableWaffoTopup() {
        return enableWaffoTopup;
    }

    public boolean isEnableWaffoPancakeTopup() {
        return enableWaffoPancakeTopup;
    }

    public boolean isEnableRedemption() {
        return enableRedemption;
    }

    public boolean isPaymentComplianceConfirmed() {
        return paymentComplianceConfirmed;
    }

    public String getPaymentComplianceTermsVersion() {
        return paymentComplianceTermsVersion;
    }
}
