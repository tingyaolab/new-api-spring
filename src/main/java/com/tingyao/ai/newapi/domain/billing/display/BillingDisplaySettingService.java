package com.tingyao.ai.newapi.domain.billing.display;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.GeneralSettingOptionKeys;
import org.springframework.stereotype.Service;

@Service
public class BillingDisplaySettingService {

    private final OptionService optionService;

    public BillingDisplaySettingService(OptionService optionService) {
        this.optionService = optionService;
    }

    public BillingDisplaySettings getSettings() {
        return new BillingDisplaySettings(
                readBoolean(
                        BillingDisplayConstants.OPTION_DISPLAY_TOKEN_STAT_ENABLED,
                        BillingDisplayConstants.DEFAULT_DISPLAY_TOKEN_STAT_ENABLED
                ),
                readQuotaDisplayType(),
                readDouble(
                        BillingDisplayConstants.OPTION_USD_EXCHANGE_RATE,
                        BillingDisplayConstants.DEFAULT_USD_EXCHANGE_RATE
                ),
                readPositiveDouble(
                        BillingDisplayConstants.OPTION_QUOTA_PER_UNIT,
                        BillingDisplayConstants.DEFAULT_QUOTA_PER_UNIT
                ),
                readString(GeneralSettingOptionKeys.CUSTOM_CURRENCY_SYMBOL,
                        GeneralSettingOptionKeys.DEFAULT_CUSTOM_CURRENCY_SYMBOL),
                readPositiveDouble(GeneralSettingOptionKeys.CUSTOM_CURRENCY_EXCHANGE_RATE,
                        Double.parseDouble(GeneralSettingOptionKeys.DEFAULT_CUSTOM_CURRENCY_EXCHANGE_RATE))
        );
    }

    private String readQuotaDisplayType() {
        return optionService.getValue(GeneralSettingOptionKeys.QUOTA_DISPLAY_TYPE)
                .orElse(BillingDisplayConstants.DEFAULT_QUOTA_DISPLAY_TYPE);
    }

    private boolean readBoolean(String key, boolean defaultValue) {
        return optionService.getValue(key)
                .map(String::trim)
                .map(value -> "true".equalsIgnoreCase(value) || "1".equals(value))
                .orElse(defaultValue);
    }

    private double readDouble(String key, double defaultValue) {
        return optionService.getValue(key)
                .map(String::trim)
                .map(value -> parseDouble(value, defaultValue))
                .orElse(defaultValue);
    }

    private double readPositiveDouble(String key, double defaultValue) {
        double value = readDouble(key, defaultValue);
        return value > 0 ? value : defaultValue;
    }

    private String readString(String key, String defaultValue) {
        return optionService.getValue(key).orElse(defaultValue);
    }

    private double parseDouble(String value, double defaultValue) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }
}
