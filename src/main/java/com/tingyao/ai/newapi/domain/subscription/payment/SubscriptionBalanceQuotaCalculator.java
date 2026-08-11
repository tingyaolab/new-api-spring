package com.tingyao.ai.newapi.domain.subscription.payment;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplayConstants;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 按 Go 的 decimal(price * QuotaPerUnit).Ceil 计算余额扣减。 */
@Component
public class SubscriptionBalanceQuotaCalculator {

    private final OptionService optionService;

    public SubscriptionBalanceQuotaCalculator(OptionService optionService) {
        this.optionService = optionService;
    }

    public long calculate(BigDecimal priceAmount) {
        if (priceAmount == null || priceAmount.signum() <= 0) {
            return 0L;
        }
        BigDecimal quotaPerUnit = readQuotaPerUnit();
        try {
            return priceAmount.multiply(quotaPerUnit)
                    .setScale(0, RoundingMode.CEILING)
                    .longValueExact();
        } catch (ArithmeticException exception) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "余额不足");
        }
    }

    private BigDecimal readQuotaPerUnit() {
        String defaultValue = BigDecimal.valueOf(BillingDisplayConstants.DEFAULT_QUOTA_PER_UNIT).toPlainString();
        String rawValue = optionService.getValue(BillingDisplayConstants.OPTION_QUOTA_PER_UNIT)
                .orElse(defaultValue);
        try {
            BigDecimal quotaPerUnit = new BigDecimal(rawValue.trim());
            if (quotaPerUnit.signum() <= 0) {
                throw invalidQuotaUnit();
            }
            return quotaPerUnit;
        } catch (NumberFormatException exception) {
            throw invalidQuotaUnit();
        }
    }

    private BusinessException invalidQuotaUnit() {
        return new BusinessException(ErrorCode.SYSTEM_ERROR, "额度单位配置错误");
    }
}
