package com.tingyao.ai.newapi.domain.payment.epay.config;

import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentMethod;
import lombok.Getter;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 一次 Option 快照解析得到的易支付配置。 */
@Getter
public class EpaySettings {

    /** 易支付网关基地址。 */
    private final URI gatewayBaseUrl;

    /** 易支付商户 ID。 */
    private final String merchantId;

    /** 易支付签名密钥。 */
    private final String merchantKey;

    /** 系统公开地址。 */
    private final String serverAddress;

    /** 回调公开地址。 */
    private final String callbackAddress;

    /** 当前前端主题。 */
    private final String theme;

    /** 充值单价。 */
    private final BigDecimal unitPrice;

    /** 基准最小充值数量。 */
    private final long minTopup;

    /** 用户分组充值倍率。 */
    private final Map<String, BigDecimal> groupRatios;

    /** 充值档位折扣。 */
    private final Map<Long, BigDecimal> amountDiscounts;

    /** 前端预设充值档位。 */
    private final List<Long> amountOptions;

    /** 易支付方式列表。 */
    private final List<EpayPaymentMethod> paymentMethods;

    public EpaySettings(URI gatewayBaseUrl,
                        String merchantId,
                        String merchantKey,
                        String serverAddress,
                        String callbackAddress,
                        String theme,
                        BigDecimal unitPrice,
                        long minTopup,
                        Map<String, BigDecimal> groupRatios,
                        Map<Long, BigDecimal> amountDiscounts,
                        List<Long> amountOptions,
                        List<EpayPaymentMethod> paymentMethods) {
        this.gatewayBaseUrl = gatewayBaseUrl;
        this.merchantId = merchantId;
        this.merchantKey = merchantKey;
        this.serverAddress = serverAddress;
        this.callbackAddress = callbackAddress;
        this.theme = theme;
        this.unitPrice = unitPrice;
        this.minTopup = minTopup;
        this.groupRatios = Collections.unmodifiableMap(new LinkedHashMap<>(groupRatios));
        this.amountDiscounts = Collections.unmodifiableMap(new LinkedHashMap<>(amountDiscounts));
        this.amountOptions = List.copyOf(amountOptions);
        this.paymentMethods = List.copyOf(paymentMethods);
    }

    public boolean supportsPaymentMethod(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) {
            return false;
        }
        for (EpayPaymentMethod method : paymentMethods) {
            if (paymentMethod.trim().equals(method.getType())) {
                return true;
            }
        }
        return false;
    }

    public BigDecimal resolveGroupRatio(String userGroup) {
        String normalizedGroup = userGroup == null || userGroup.isBlank() ? "default" : userGroup.trim();
        BigDecimal ratio = groupRatios.getOrDefault(
                normalizedGroup, groupRatios.getOrDefault("default", BigDecimal.ONE));
        return ratio == null || ratio.signum() <= 0 ? BigDecimal.ONE : ratio;
    }

    public BigDecimal resolveDiscount(long requestedAmount) {
        BigDecimal discount = amountDiscounts.get(requestedAmount);
        return discount == null || discount.signum() <= 0 ? BigDecimal.ONE : discount;
    }
}
