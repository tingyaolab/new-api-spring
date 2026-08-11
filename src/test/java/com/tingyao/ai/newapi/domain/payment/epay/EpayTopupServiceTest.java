package com.tingyao.ai.newapi.domain.payment.epay;

import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettings;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettingsResolver;
import com.tingyao.ai.newapi.domain.payment.epay.protocol.EpayProtocolClient;
import com.tingyao.ai.newapi.domain.payment.topup.TopupOrderService;
import com.tingyao.ai.newapi.domain.payment.topup.TopupPricingService;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupPricing;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.repository.TopupRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EpayTopupServiceTest {

    @Test
    void previewRejectsExactlyOneCentLikeGoAmountEndpoint() {
        EpaySettingsResolver settingsResolver = mock(EpaySettingsResolver.class);
        EpaySettings settings = mock(EpaySettings.class);
        TopupPricingService pricingService = mock(TopupPricingService.class);
        when(settingsResolver.resolveForTopup()).thenReturn(settings);
        when(settings.getMinTopup()).thenReturn(1L);
        when(settings.getUnitPrice()).thenReturn(BigDecimal.ONE);
        when(settings.resolveGroupRatio("default")).thenReturn(BigDecimal.ONE);
        when(settings.resolveDiscount(1L)).thenReturn(BigDecimal.ONE);
        when(pricingService.calculate(1L, 1L, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE))
                .thenReturn(new TopupPricing(1L, new BigDecimal("0.01")));
        EpayTopupService service = new EpayTopupService(
                settingsResolver,
                mock(EpayProtocolClient.class),
                mock(EpayPaymentUrlBuilder.class),
                mock(EpayTradeNumberGenerator.class),
                pricingService,
                mock(TopupRepository.class),
                mock(TopupOrderService.class),
                Clock.systemUTC()
        );

        assertThatThrownBy(() -> service.preview(1L, "default"))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage("topup.money_too_low");
    }
}
