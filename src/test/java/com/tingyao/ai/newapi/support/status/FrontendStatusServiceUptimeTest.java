package com.tingyao.ai.newapi.support.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import com.tingyao.ai.newapi.support.status.console.ConsoleStatusContentResolver;
import com.tingyao.ai.newapi.support.status.passkey.PasskeyStatusSettingsResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FrontendStatusServiceUptimeTest {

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
    void readsCurrentGoKeyInsteadOfLegacyCamelCaseKey() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(ConsoleOptionKeys.UPTIME_KUMA_ENABLED, "false");
        values.put("UptimeKumaEnabled", "true");
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(values));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status.get("uptime_kuma_enabled")).isEqualTo(false);
    }

    @Test
    void usesGoDefaultWhenSnapshotHasNoUptimeSwitch() {
        when(optionService.getCurrentSnapshot()).thenReturn(OptionSnapshot.empty());

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status.get("uptime_kuma_enabled")).isEqualTo(true);
    }
}
