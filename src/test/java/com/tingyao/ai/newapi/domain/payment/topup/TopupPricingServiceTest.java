package com.tingyao.ai.newapi.domain.payment.topup;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplayConstants;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettings;
import com.tingyao.ai.newapi.domain.payment.topup.config.MockTopupSettingsService;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupPricing;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TopupPricingServiceTest {

    private MockTopupSettingsService mockTopupSettingsService;
    private BillingDisplaySettingService billingDisplaySettingService;
    private TopupPricingService topupPricingService;

    @BeforeEach
    void setUp() {
        mockTopupSettingsService = mock(MockTopupSettingsService.class);
        billingDisplaySettingService = mock(BillingDisplaySettingService.class);
        topupPricingService = new TopupPricingService(mockTopupSettingsService, billingDisplaySettingService);

        when(mockTopupSettingsService.getMinTopup()).thenReturn(1L);
        when(mockTopupSettingsService.getUnitPrice()).thenReturn(new BigDecimal("1.25"));
        when(mockTopupSettingsService.getGroupRatio("vip")).thenReturn(new BigDecimal("1.2"));
        when(mockTopupSettingsService.getDiscount(2L)).thenReturn(new BigDecimal("0.9"));
    }

    @Test
    void calculateUsesDecimalPricingForCurrencyDisplay() {
        when(billingDisplaySettingService.getSettings()).thenReturn(settings(
                BillingDisplayConstants.DISPLAY_TYPE_USD, 500000D));

        TopupPricing pricing = topupPricingService.calculate(2L, "vip");

        assertThat(pricing.getNormalizedAmount()).isEqualTo(2L);
        assertThat(pricing.getMoney()).isEqualByComparingTo("2.70");
        assertThat(topupPricingService.calculateCreditQuota(2L)).isEqualTo(1_000_000);
    }

    @Test
    void calculateUsesQuotaUnitForTokenDisplayMinimumAndOrderAmount() {
        when(mockTopupSettingsService.getMinTopup()).thenReturn(2L);
        when(mockTopupSettingsService.getUnitPrice()).thenReturn(BigDecimal.ONE);
        when(mockTopupSettingsService.getGroupRatio("default")).thenReturn(BigDecimal.ONE);
        when(mockTopupSettingsService.getDiscount(1_000_000L)).thenReturn(BigDecimal.ONE);
        when(billingDisplaySettingService.getSettings()).thenReturn(settings(
                BillingDisplayConstants.DISPLAY_TYPE_TOKENS, 500000D));

        TopupPricing pricing = topupPricingService.calculate(1_000_000L, "default");

        assertThat(pricing.getNormalizedAmount()).isEqualTo(2L);
        assertThat(pricing.getMoney()).isEqualByComparingTo("2.00");
        assertThat(topupPricingService.getMinimumRequestedAmount()).isEqualTo(1_000_000L);
        assertThatThrownBy(() -> topupPricingService.calculate(999_999L, "default"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("topup.amount_min");
    }

    private BillingDisplaySettings settings(String displayType, double quotaPerUnit) {
        return new BillingDisplaySettings(true, displayType, 1D, quotaPerUnit);
    }
}
