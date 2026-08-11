package com.tingyao.ai.newapi.support.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys;
import com.tingyao.ai.newapi.support.status.console.ConsoleStatusContentResolver;
import com.tingyao.ai.newapi.support.status.passkey.PasskeyStatusSettingsResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FrontendStatusServiceOAuthTest {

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
    void returnsDiscordAndOidcStatusFromCurrentStructuredOptionKeys() {
        when(optionService.getCurrentSnapshot()).thenReturn(new OptionSnapshot(Map.of(
                AuthenticationOptionKeys.DISCORD_ENABLED, "true",
                AuthenticationOptionKeys.DISCORD_CLIENT_ID, "discord-client-id",
                AuthenticationOptionKeys.OIDC_ENABLED, "true",
                AuthenticationOptionKeys.OIDC_CLIENT_ID, "oidc-client-id",
                AuthenticationOptionKeys.OIDC_AUTHORIZATION_ENDPOINT, "https://idp.example.com/authorize",
                "DiscordOAuthEnabled", "false",
                "DiscordClientId", "legacy-discord-client-id",
                "OIDCEnabled", "false",
                "OIDCClientId", "legacy-oidc-client-id",
                "OIDCAuthorizationEndpoint", "https://legacy.example.com/authorize"
        )));

        Map<String, Object> status = frontendStatusService.buildFrontendStatusData();

        assertThat(status)
                .containsEntry("discord_oauth", true)
                .containsEntry("discord_client_id", "discord-client-id")
                .containsEntry("oidc_enabled", true)
                .containsEntry("oidc_client_id", "oidc-client-id")
                .containsEntry("oidc_authorization_endpoint", "https://idp.example.com/authorize");
    }
}
