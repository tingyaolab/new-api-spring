package com.tingyao.ai.newapi.support.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.PasskeyOptionKeys;
import com.tingyao.ai.newapi.support.status.console.ConsoleStatusContentResolver;
import com.tingyao.ai.newapi.support.status.passkey.PasskeyStatusSettingsResolver;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FrontendStatusServicePasskeyTest {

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
    void usesCurrentPasskeyKeysAndGoStatusFallbacks() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("ServerAddress", "https://passkey.example.com:8443");
        values.put(PasskeyOptionKeys.ENABLED, "true");
        values.put(PasskeyOptionKeys.RP_DISPLAY_NAME, "Passkey API");
        values.put(PasskeyOptionKeys.RP_ID, "");
        values.put(PasskeyOptionKeys.ORIGINS, "[]");
        values.put(PasskeyOptionKeys.ALLOW_INSECURE_ORIGIN, "true");
        values.put(PasskeyOptionKeys.USER_VERIFICATION, "required");
        values.put(PasskeyOptionKeys.ATTACHMENT_PREFERENCE, "cross-platform");
        values.put("PasskeyEnabled", "false");
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(values));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status)
                .containsEntry("passkey_login", true)
                .containsEntry("passkey_display_name", "Passkey API")
                .containsEntry("passkey_rp_id", "passkey.example.com:8443")
                .containsEntry("passkey_origins", "https://passkey.example.com:8443")
                .containsEntry("passkey_allow_insecure", true)
                .containsEntry("passkey_user_verification", "required")
                .containsEntry("passkey_attachment", "cross-platform");
    }

    @Test
    void usesGoPasskeyDefaultsWhenSnapshotDoesNotContainSettings() {
        when(optionService.getCurrentSnapshot()).thenReturn(OptionSnapshot.empty());

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status)
                .containsEntry("passkey_login", false)
                .containsEntry("passkey_display_name", "New API")
                .containsEntry("passkey_rp_id", "")
                .containsEntry("passkey_origins", "")
                .containsEntry("passkey_allow_insecure", false)
                .containsEntry("passkey_user_verification", PasskeyOptionKeys.DEFAULT_USER_VERIFICATION)
                .containsEntry("passkey_attachment", "");
    }
}
