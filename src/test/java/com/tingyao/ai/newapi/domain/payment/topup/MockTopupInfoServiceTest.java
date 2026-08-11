package com.tingyao.ai.newapi.domain.payment.topup;

import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.epay.EpayTopupService;
import com.tingyao.ai.newapi.domain.payment.topup.config.MockTopupSettingsService;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MockTopupInfoServiceTest {

    private PaymentComplianceService paymentComplianceService;
    private MockTopupSettingsService mockTopupSettingsService;
    private TopupPricingService topupPricingService;
    private EpayTopupService epayTopupService;
    private MockTopupInfoService mockTopupInfoService;

    @BeforeEach
    void setUp() {
        paymentComplianceService = mock(PaymentComplianceService.class);
        mockTopupSettingsService = mock(MockTopupSettingsService.class);
        topupPricingService = mock(TopupPricingService.class);
        epayTopupService = mock(EpayTopupService.class);
        when(epayTopupService.findOnlineTopupSettings()).thenReturn(Optional.empty());
        mockTopupInfoService = new MockTopupInfoService(
                paymentComplianceService, mockTopupSettingsService, topupPricingService, epayTopupService);
    }

    @Test
    void getInfoExposesOnlyMockPaymentAfterComplianceConfirmation() {
        Map<Long, BigDecimal> discounts = new LinkedHashMap<>();
        discounts.put(10L, new BigDecimal("0.90"));
        when(paymentComplianceService.isConfirmed()).thenReturn(true);
        when(paymentComplianceService.getTermsVersion()).thenReturn("2026-07");
        when(mockTopupSettingsService.isEnabled()).thenReturn(true);
        when(mockTopupSettingsService.getConfiguredDiscounts()).thenReturn(discounts);
        when(topupPricingService.getMinimumRequestedAmount()).thenReturn(2L);

        MockTopupInfo info = mockTopupInfoService.getInfo();

        assertThat(info.isEnableOnlineTopup()).isTrue();
        assertThat(info.getPayMethods()).singleElement()
                .satisfies(method -> assertThat(method.getType()).isEqualTo("mock"));
        assertThat(info.getAmountOptions()).containsExactly(10L);
        assertThat(info.getDiscount()).containsEntry(10L, new BigDecimal("0.90"));
        assertThat(info.isEnableStripeTopup()).isFalse();
        assertThat(info.isEnableCreemTopup()).isFalse();
        assertThat(info.isEnableWaffoTopup()).isFalse();
        assertThat(info.isEnableWaffoPancakeTopup()).isFalse();
    }

    @Test
    void getInfoHidesMockPaymentBeforeComplianceConfirmation() {
        when(paymentComplianceService.isConfirmed()).thenReturn(false);
        when(paymentComplianceService.getTermsVersion()).thenReturn("");
        when(mockTopupSettingsService.getConfiguredDiscounts()).thenReturn(Map.of());
        when(topupPricingService.getMinimumRequestedAmount()).thenReturn(1L);

        MockTopupInfo info = mockTopupInfoService.getInfo();

        assertThat(info.isEnableOnlineTopup()).isFalse();
        assertThat(info.getPayMethods()).isEmpty();
        assertThat(info.isEnableRedemption()).isFalse();
    }
}
