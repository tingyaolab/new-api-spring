package com.tingyao.ai.newapi.domain.billing.display;

import com.tingyao.ai.newapi.domain.option.constant.GeneralSettingOptionKeys;

public final class BillingDisplayConstants {

    public static final String OPTION_DISPLAY_TOKEN_STAT_ENABLED = "DisplayTokenStatEnabled";
    public static final String OPTION_USD_EXCHANGE_RATE = "USDExchangeRate";
    public static final String OPTION_QUOTA_PER_UNIT = "QuotaPerUnit";

    public static final String DISPLAY_TYPE_USD = "USD";
    public static final String DISPLAY_TYPE_CNY = "CNY";
    public static final String DISPLAY_TYPE_TOKENS = "TOKENS";
    public static final String DISPLAY_TYPE_CUSTOM = "CUSTOM";

    public static final boolean DEFAULT_DISPLAY_TOKEN_STAT_ENABLED = true;
    public static final String DEFAULT_QUOTA_DISPLAY_TYPE = GeneralSettingOptionKeys.DEFAULT_QUOTA_DISPLAY_TYPE;
    public static final double DEFAULT_USD_EXCHANGE_RATE = 1.0D;
    public static final double DEFAULT_QUOTA_PER_UNIT = 500000D;
    public static final double UNLIMITED_AMOUNT = 100000000D;

    private BillingDisplayConstants() {
    }
}
