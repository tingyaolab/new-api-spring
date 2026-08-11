package com.tingyao.ai.newapi.domain.billing.funding;

public enum BillingFundingPreference {

    SUBSCRIPTION_FIRST("subscription_first"),
    WALLET_FIRST("wallet_first"),
    SUBSCRIPTION_ONLY("subscription_only"),
    WALLET_ONLY("wallet_only");

    private final String value;

    BillingFundingPreference(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static BillingFundingPreference normalize(String value) {
        if (value == null || value.isBlank()) {
            return SUBSCRIPTION_FIRST;
        }
        String trimmedValue = value.trim();
        for (BillingFundingPreference preference : values()) {
            if (preference.value.equals(trimmedValue)) {
                return preference;
            }
        }
        return SUBSCRIPTION_FIRST;
    }
}
