package com.tingyao.ai.newapi.domain.billing.display;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class QuotaDisplayFormatterTest {

    @Test
    void formatsCustomQuotaWithConfiguredCurrency() {
        BillingDisplaySettings settings = new BillingDisplaySettings(
                true, BillingDisplayConstants.DISPLAY_TYPE_CUSTOM, 7.2D, 500000D, "€", 1.25D);

        assertThat(QuotaDisplayFormatter.formatLogQuota(1_000_000, settings)).isEqualTo("€2.500000 额度");
    }

    @Test
    void fallsBackToGoCustomCurrencyDefaults() {
        BillingDisplaySettings settings = new BillingDisplaySettings(
                true, BillingDisplayConstants.DISPLAY_TYPE_CUSTOM, 7.2D, 500000D, "", 0D);

        assertThat(QuotaDisplayFormatter.formatLogQuota(500_000, settings)).isEqualTo("¤1.000000 额度");
    }
}
