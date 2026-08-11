package com.tingyao.ai.newapi.domain.billing.display;

import java.util.Locale;

/** 按 Go LogQuota 规则格式化日志中的额度。 */
public final class QuotaDisplayFormatter {

    private QuotaDisplayFormatter() {
    }

    public static String formatLogQuota(int quota, BillingDisplaySettings settings) {
        if (BillingDisplayConstants.DISPLAY_TYPE_TOKENS.equals(settings.getQuotaDisplayType())) {
            return quota + " 点额度";
        }

        double amount = quota / settings.getQuotaPerUnit();
        if (BillingDisplayConstants.DISPLAY_TYPE_CNY.equals(settings.getQuotaDisplayType())) {
            return String.format(Locale.ROOT, "¥%.6f 额度", amount * settings.getUsdExchangeRate());
        }
        if (BillingDisplayConstants.DISPLAY_TYPE_CUSTOM.equals(settings.getQuotaDisplayType())) {
            return String.format(Locale.ROOT, "%s%.6f 额度",
                    settings.getCustomCurrencySymbol(), amount * settings.getCustomCurrencyExchangeRate());
        }
        return String.format(Locale.ROOT, "＄%.6f 额度", amount);
    }
}
