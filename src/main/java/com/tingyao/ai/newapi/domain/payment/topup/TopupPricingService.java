package com.tingyao.ai.newapi.domain.payment.topup;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplayConstants;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettings;
import com.tingyao.ai.newapi.domain.payment.topup.config.MockTopupSettingsService;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupPricing;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

@Service
public class TopupPricingService {

    private final MockTopupSettingsService mockTopupSettingsService;
    private final BillingDisplaySettingService billingDisplaySettingService;

    public TopupPricingService(MockTopupSettingsService mockTopupSettingsService,
                               BillingDisplaySettingService billingDisplaySettingService) {
        this.mockTopupSettingsService = mockTopupSettingsService;
        this.billingDisplaySettingService = billingDisplaySettingService;
    }

    public TopupPricing calculate(long requestedAmount, String userGroup) {
        return calculate(
                requestedAmount,
                mockTopupSettingsService.getMinTopup(),
                mockTopupSettingsService.getUnitPrice(),
                mockTopupSettingsService.getGroupRatio(userGroup),
                mockTopupSettingsService.getDiscount(requestedAmount)
        );
    }

    /** 复用展示单位换算和额度边界，为真实网关提供同一套计价规则。 */
    public TopupPricing calculate(long requestedAmount,
                                  long minimumTopup,
                                  BigDecimal unitPrice,
                                  BigDecimal groupRatio,
                                  BigDecimal discount) {
        // Go 的 MinTopUp 在令牌展示时需要先转换为前端输入单位。
        BillingDisplaySettings displaySettings = billingDisplaySettingService.getSettings();
        long minimumRequestedAmount = resolveMinimumRequestedAmount(displaySettings, minimumTopup);
        if (requestedAmount < minimumRequestedAmount) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT,
                    I18nMessageKeys.TOPUP_AMOUNT_MIN,
                    Map.of("Min", minimumRequestedAmount)
            );
        }

        BigDecimal baseAmount = normalizeDisplayAmount(requestedAmount, displaySettings);
        // 订单 amount 始终保存可用于结算的基准数量。
        long normalizedAmount = toNormalizedAmount(baseAmount);
        calculateCreditQuota(normalizedAmount, displaySettings);
        BigDecimal money = baseAmount
                .multiply(unitPrice)
                .multiply(groupRatio)
                .multiply(discount)
                .setScale(2, RoundingMode.HALF_UP);
        if (money.compareTo(new BigDecimal("0.01")) < 0) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.TOPUP_MONEY_TOO_LOW);
        }

        return new TopupPricing(normalizedAmount, money);
    }

    public int calculateCreditQuota(long normalizedAmount) {
        return calculateCreditQuota(normalizedAmount, billingDisplaySettingService.getSettings());
    }

    /**
     * 按当前展示单位返回前端可输入的最小充值值。
     * 避免 Token 展示模式把基准金额直接显示给用户。
     */
    public long getMinimumRequestedAmount() {
        return getMinimumRequestedAmount(mockTopupSettingsService.getMinTopup());
    }

    public long getMinimumRequestedAmount(long minimumTopup) {
        return resolveMinimumRequestedAmount(billingDisplaySettingService.getSettings(), minimumTopup);
    }

    private int calculateCreditQuota(long normalizedAmount, BillingDisplaySettings displaySettings) {
        BigDecimal quotaPerUnit = BigDecimal.valueOf(displaySettings.getQuotaPerUnit());
        BigDecimal quota = BigDecimal.valueOf(normalizedAmount).multiply(quotaPerUnit);
        try {
            long quotaValue = quota.setScale(0, RoundingMode.DOWN).longValueExact();
            if (quotaValue <= 0 || quotaValue > Integer.MAX_VALUE) {
                throwQuotaOverflow();
            }
            return (int) quotaValue;
        } catch (ArithmeticException exception) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.TOPUP_INVALID_QUOTA);
        }
    }

    private long resolveMinimumRequestedAmount(BillingDisplaySettings displaySettings, long minimumTopup) {
        BigDecimal minimum = BigDecimal.valueOf(minimumTopup);
        if (BillingDisplayConstants.DISPLAY_TYPE_TOKENS.equals(displaySettings.getQuotaDisplayType())) {
            minimum = minimum.multiply(BigDecimal.valueOf(displaySettings.getQuotaPerUnit()));
        }
        try {
            return minimum.setScale(0, RoundingMode.DOWN).longValueExact();
        } catch (ArithmeticException exception) {
            throw new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.TOPUP_INVALID_QUOTA);
        }
    }

    private BigDecimal normalizeDisplayAmount(long requestedAmount, BillingDisplaySettings displaySettings) {
        BigDecimal amount = BigDecimal.valueOf(requestedAmount);
        if (!BillingDisplayConstants.DISPLAY_TYPE_TOKENS.equals(displaySettings.getQuotaDisplayType())) {
            return amount;
        }
        return amount.divide(BigDecimal.valueOf(displaySettings.getQuotaPerUnit()), 12, RoundingMode.DOWN);
    }

    private long toNormalizedAmount(BigDecimal amount) {
        try {
            return amount.setScale(0, RoundingMode.DOWN).longValueExact();
        } catch (ArithmeticException exception) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.TOPUP_INVALID_QUOTA);
        }
    }

    private int throwQuotaOverflow() {
        throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.TOPUP_INVALID_QUOTA);
    }
}
