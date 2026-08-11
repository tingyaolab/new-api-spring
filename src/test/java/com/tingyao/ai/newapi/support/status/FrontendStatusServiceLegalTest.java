package com.tingyao.ai.newapi.support.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.LegalOptionKeys;
import com.tingyao.ai.newapi.support.status.console.ConsoleStatusContentResolver;
import com.tingyao.ai.newapi.support.status.passkey.PasskeyStatusSettingsResolver;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FrontendStatusServiceLegalTest {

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
    void enablesLegalLinksUsingCurrentKeysAndGoNonEmptyRule() {
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(Map.of(
                LegalOptionKeys.USER_AGREEMENT, " ",
                LegalOptionKeys.PRIVACY_POLICY, "privacy",
                "UserAgreement", "",
                "PrivacyPolicy", ""
        )));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status.get("user_agreement_enabled")).isEqualTo(true);
        assertThat(status.get("privacy_policy_enabled")).isEqualTo(true);
    }

    @Test
    void disablesLegalLinksWhenCurrentKeysAreAbsent() {
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(Map.of(
                "UserAgreement", "legacy agreement",
                "PrivacyPolicy", "legacy privacy"
        )));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status.get("user_agreement_enabled")).isEqualTo(false);
        assertThat(status.get("privacy_policy_enabled")).isEqualTo(false);
    }
}
