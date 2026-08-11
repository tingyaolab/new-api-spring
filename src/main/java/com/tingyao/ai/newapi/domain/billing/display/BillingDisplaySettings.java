package com.tingyao.ai.newapi.domain.billing.display;

public class BillingDisplaySettings {

    private final boolean displayTokenStatEnabled;
    private final String quotaDisplayType;
    private final double usdExchangeRate;
    private final double quotaPerUnit;
    private final String customCurrencySymbol;
    private final double customCurrencyExchangeRate;

    public BillingDisplaySettings(boolean displayTokenStatEnabled,
                                  String quotaDisplayType,
                                  double usdExchangeRate,
                                  double quotaPerUnit) {
        this(displayTokenStatEnabled, quotaDisplayType, usdExchangeRate, quotaPerUnit, "¤", 1.0D);
    }

    public BillingDisplaySettings(boolean displayTokenStatEnabled,
                                  String quotaDisplayType,
                                  double usdExchangeRate,
                                  double quotaPerUnit,
                                  String customCurrencySymbol,
                                  double customCurrencyExchangeRate) {
        this.displayTokenStatEnabled = displayTokenStatEnabled;
        this.quotaDisplayType = quotaDisplayType;
        this.usdExchangeRate = usdExchangeRate;
        this.quotaPerUnit = quotaPerUnit;
        this.customCurrencySymbol = customCurrencySymbol == null || customCurrencySymbol.isEmpty()
                ? "¤" : customCurrencySymbol;
        this.customCurrencyExchangeRate = customCurrencyExchangeRate > 0 ? customCurrencyExchangeRate : 1.0D;
    }

    public boolean isDisplayTokenStatEnabled() {
        return displayTokenStatEnabled;
    }

    public String getQuotaDisplayType() {
        return quotaDisplayType;
    }

    public double getUsdExchangeRate() {
        return usdExchangeRate;
    }

    public double getQuotaPerUnit() {
        return quotaPerUnit;
    }

    public String getCustomCurrencySymbol() {
        return customCurrencySymbol;
    }

    public double getCustomCurrencyExchangeRate() {
        return customCurrencyExchangeRate;
    }
}
