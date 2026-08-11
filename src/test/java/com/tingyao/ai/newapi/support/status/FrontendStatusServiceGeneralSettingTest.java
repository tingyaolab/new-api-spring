package com.tingyao.ai.newapi.support.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.GeneralSettingOptionKeys;
import com.tingyao.ai.newapi.support.status.console.ConsoleStatusContentResolver;
import com.tingyao.ai.newapi.support.status.passkey.PasskeyStatusSettingsResolver;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FrontendStatusServiceGeneralSettingTest {

    private OptionService optionService;
    private FrontendStatusService frontendStatusService;

    @BeforeEach
    void setUp() {
        SetupStateService setupStateService = mock(SetupStateService.class);
        when(setupStateService.getCurrentSnapshot()).thenReturn(new SetupStateSnapshot(true, true));
        optionService = mock(OptionService.class);
        ObjectMapper objectMapper = new ObjectMapper();
        frontendStatusService = new FrontendStatusService(
                new NewApiProperties(), setupStateService, optionService, objectMapper,
                new ConsoleStatusContentResolver(objectMapper), new PasskeyStatusSettingsResolver());
    }

    @Test
    void returnsGeneralSettingValuesUsingCurrentKeysAndGoStatusTypes() {
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(Map.of(
                GeneralSettingOptionKeys.DOCS_LINK, "https://docs.example.com",
                GeneralSettingOptionKeys.QUOTA_DISPLAY_TYPE, "CUSTOM",
                GeneralSettingOptionKeys.CUSTOM_CURRENCY_SYMBOL, "€",
                GeneralSettingOptionKeys.CUSTOM_CURRENCY_EXCHANGE_RATE, "1.25",
                "QuotaDisplayType", "TOKENS",
                "DocsLink", "https://legacy.example.com"
        )));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status.get("docs_link")).isEqualTo("https://docs.example.com");
        assertThat(status.get("display_in_currency")).isEqualTo(true);
        assertThat(status.get("quota_display_type")).isEqualTo("CUSTOM");
        assertThat(status.get("custom_currency_symbol")).isEqualTo("€");
        assertThat(status.get("custom_currency_exchange_rate")).isEqualTo(1.25D);
    }

    @Test
    void usesGoGeneralSettingDefaultsWhenSnapshotIsEmpty() {
        when(optionService.getCurrentSnapshot()).thenReturn(OptionSnapshot.empty());

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status.get("docs_link")).isEqualTo(GeneralSettingOptionKeys.DEFAULT_DOCS_LINK);
        assertThat(status.get("display_in_currency")).isEqualTo(true);
        assertThat(status.get("quota_display_type")).isEqualTo("USD");
        assertThat(status.get("custom_currency_symbol")).isEqualTo("¤");
        assertThat(status.get("custom_currency_exchange_rate")).isEqualTo(1.0D);
    }
}
