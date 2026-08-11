package com.tingyao.ai.newapi.domain.payment.epay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettings;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettingsResolver;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ThemeOptionConsumerTest {

    @Test
    void subscriptionReturnUsesCurrentThemeKey() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(ThemeOptionKeys.FRONTEND)).thenReturn(Optional.of(ThemeOptionKeys.DEFAULT_THEME));
        when(optionService.getValue("ServerAddress")).thenReturn(Optional.of("https://app.example.com"));
        EpayPaymentUrlBuilder builder = new EpayPaymentUrlBuilder(optionService);

        String url = builder.buildSubscriptionConsoleUrl("pending");

        assertThat(url).isEqualTo("https://app.example.com/wallet?pay=pending");
        verify(optionService, never()).getValue("Theme");
    }

    @Test
    void configuredEpaySettingsUseCurrentThemeKey() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("PayAddress", "https://pay.example.com");
        values.put("EpayId", "1001");
        values.put("EpayKey", "secret");
        values.put(ThemeOptionKeys.FRONTEND, ThemeOptionKeys.DEFAULT_THEME);
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(values.get(invocation.getArgument(0))));
        EpaySettingsResolver resolver = new EpaySettingsResolver(
                optionService, new ObjectMapper(), mock(PaymentComplianceService.class));

        EpaySettings settings = resolver.resolveConfigured();

        assertThat(settings.getTheme()).isEqualTo(ThemeOptionKeys.DEFAULT_THEME);
        verify(optionService, never()).getValue("Theme");
    }
}
