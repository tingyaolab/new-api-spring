package com.tingyao.ai.newapi.support.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import com.tingyao.ai.newapi.support.status.console.ConsoleStatusContentResolver;
import com.tingyao.ai.newapi.support.status.passkey.PasskeyStatusSettingsResolver;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FrontendStatusServiceThemeTest {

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
    void returnsCurrentThemeStringInsteadOfLegacyThemeObject() {
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(Map.of(
                ThemeOptionKeys.FRONTEND, ThemeOptionKeys.DEFAULT_THEME,
                "Theme", "{}"
        )));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status.get("theme")).isEqualTo(ThemeOptionKeys.DEFAULT_THEME);
    }

    @Test
    void usesGoClassicThemeDefaultWhenSnapshotDoesNotContainTheme() {
        when(optionService.getCurrentSnapshot()).thenReturn(OptionSnapshot.empty());

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status.get("theme")).isEqualTo(ThemeOptionKeys.DEFAULT_FRONTEND_THEME);
    }
}
