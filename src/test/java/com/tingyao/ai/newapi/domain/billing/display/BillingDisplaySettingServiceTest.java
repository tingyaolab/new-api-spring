package com.tingyao.ai.newapi.domain.billing.display;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.GeneralSettingOptionKeys;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BillingDisplaySettingServiceTest {

    @Test
    void readsCurrentGeneralSettingKeysAndPreservesGoDisplayType() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(GeneralSettingOptionKeys.QUOTA_DISPLAY_TYPE)).thenReturn(Optional.of("CUSTOM"));
        when(optionService.getValue(GeneralSettingOptionKeys.CUSTOM_CURRENCY_SYMBOL)).thenReturn(Optional.of("€"));
        when(optionService.getValue(GeneralSettingOptionKeys.CUSTOM_CURRENCY_EXCHANGE_RATE)).thenReturn(Optional.of("1.25"));
        when(optionService.getValue(BillingDisplayConstants.OPTION_DISPLAY_TOKEN_STAT_ENABLED))
                .thenReturn(Optional.empty());
        when(optionService.getValue(BillingDisplayConstants.OPTION_USD_EXCHANGE_RATE)).thenReturn(Optional.empty());
        when(optionService.getValue(BillingDisplayConstants.OPTION_QUOTA_PER_UNIT)).thenReturn(Optional.empty());

        BillingDisplaySettings settings = new BillingDisplaySettingService(optionService).getSettings();

        assertThat(settings.getQuotaDisplayType()).isEqualTo("CUSTOM");
        assertThat(settings.getCustomCurrencySymbol()).isEqualTo("€");
        assertThat(settings.getCustomCurrencyExchangeRate()).isEqualTo(1.25D);
    }
}
