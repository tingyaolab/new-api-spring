package com.tingyao.ai.newapi.domain.systemsetting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.RatioOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.ModelRequestRateLimitOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.StatusCodeRangeOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.PasskeyOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import com.tingyao.ai.newapi.domain.systemsetting.validation.ThemeOptionUpdateValidator;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemSettingCommandServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldRejectInvalidConsoleSettingsBeforePersistence() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                ConsoleOptionKeys.API_INFO,
                objectMapper.readTree("[{\"url\":\"https://api.example.com\",\"route\":\"route\","
                        + "\"description\":\"description\",\"color\":\"invalid\"}]"));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OPTION_CONSOLE_SETTINGS_INVALID);
        verify(optionService, never()).updateValue(org.mockito.ArgumentMatchers.eq(ConsoleOptionKeys.API_INFO),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void shouldPersistGoCompatibleConsoleSettings() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));
        String value = "[{\"content\":\"notice\",\"publishDate\":\"2026-08-01T10:00:00Z\",\"type\":\"success\"}]";

        OptionUpdateResult result = service.updateOption(
                ConsoleOptionKeys.ANNOUNCEMENTS, objectMapper.readTree(value));

        assertThat(result.isAccepted()).isTrue();
        verify(optionService).updateValue(ConsoleOptionKeys.ANNOUNCEMENTS, value);
    }

    @Test
    void shouldRejectInvalidAutomaticDisableStatusCodeRulesBeforePersistence() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES,
                objectMapper.readTree("\"401,99,500-503,abc\""));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OPTION_HTTP_STATUS_CODE_RULES_INVALID);
        assertThat(result.getParameters()).containsEntry("Rules", "99, abc");
        verify(optionService, never()).updateValue(StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES,
                "401,99,500-503,abc");
    }

    @Test
    void shouldPersistNormalizedFormatInputForAutomaticRetryStatusCodeRules() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                StatusCodeRangeOptionKeys.AUTOMATIC_RETRY_STATUS_CODES,
                objectMapper.readTree("\"401， 500 - 503\""));

        assertThat(result.isAccepted()).isTrue();
        verify(optionService).updateValue(StatusCodeRangeOptionKeys.AUTOMATIC_RETRY_STATUS_CODES,
                "401， 500 - 503");
    }

    @Test
    void shouldPersistCurrentUptimeKumaEnabledKey() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class), new ThemeOptionUpdateValidator());

        OptionUpdateResult result = service.updateOption(
                ConsoleOptionKeys.UPTIME_KUMA_ENABLED, objectMapper.readTree("false"));

        assertThat(result.isAccepted()).isTrue();
        verify(optionService).updateValue(ConsoleOptionKeys.UPTIME_KUMA_ENABLED, "false");
    }

    @Test
    void shouldPersistCurrentConsoleContentKey() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));
        String announcements = "[{\"content\":\"notice\",\"publishDate\":\"2026-08-01T10:00:00Z\"}]";

        OptionUpdateResult result = service.updateOption(
                ConsoleOptionKeys.ANNOUNCEMENTS, objectMapper.readTree(announcements));

        assertThat(result.isAccepted()).isTrue();
        verify(optionService).updateValue(ConsoleOptionKeys.ANNOUNCEMENTS, announcements);
    }

    @Test
    void shouldPersistCurrentThemeKey() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                ThemeOptionKeys.FRONTEND, objectMapper.readTree("\"default\""));

        assertThat(result.isAccepted()).isTrue();
        verify(optionService).updateValue(ThemeOptionKeys.FRONTEND, ThemeOptionKeys.DEFAULT_THEME);
    }

    @Test
    void shouldRejectUnsupportedThemeBeforePersistence() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                ThemeOptionKeys.FRONTEND, objectMapper.readTree("\"unsupported\""));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OPTION_THEME_INVALID);
        verify(optionService, never()).updateValue(ThemeOptionKeys.FRONTEND, "unsupported");
    }

    @Test
    void shouldPersistCurrentPasskeyKey() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                PasskeyOptionKeys.ENABLED, objectMapper.readTree("true"));

        assertThat(result.isAccepted()).isTrue();
        verify(optionService).updateValue(PasskeyOptionKeys.ENABLED, "true");
    }

    @Test
    void shouldRejectTurnstileEnableWhenSiteKeyIsMissing() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(AuthenticationOptionKeys.TURNSTILE_SITE_KEY)).thenReturn(Optional.empty());
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                AuthenticationOptionKeys.TURNSTILE_CHECK_ENABLED, objectMapper.readTree("true"));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OPTION_TURNSTILE_CONFIG_REQUIRED);
        verify(optionService, never()).updateValue(AuthenticationOptionKeys.TURNSTILE_CHECK_ENABLED, "true");
    }

    @Test
    void shouldEnableTurnstileWhenSiteKeyIsConfigured() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(AuthenticationOptionKeys.TURNSTILE_SITE_KEY)).thenReturn(Optional.of("site-key"));
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                AuthenticationOptionKeys.TURNSTILE_CHECK_ENABLED, objectMapper.readTree("true"));

        assertThat(result.isAccepted()).isTrue();
        verify(optionService).updateValue(AuthenticationOptionKeys.TURNSTILE_CHECK_ENABLED, "true");
    }

    @Test
    void shouldRejectLinuxDoEnableWhenClientIdIsMissing() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(AuthenticationOptionKeys.LINUX_DO_CLIENT_ID)).thenReturn(Optional.of(""));
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                AuthenticationOptionKeys.LINUX_DO_OAUTH_ENABLED, objectMapper.readTree("true"));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OPTION_LINUXDO_CONFIG_REQUIRED);
        verify(optionService, never()).updateValue(AuthenticationOptionKeys.LINUX_DO_OAUTH_ENABLED, "true");
    }

    @Test
    void shouldRejectWechatEnableWhenRelayAddressIsMissing() throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(AuthenticationOptionKeys.WECHAT_SERVER_ADDRESS)).thenReturn(Optional.empty());
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                AuthenticationOptionKeys.WECHAT_AUTH_ENABLED, objectMapper.readTree("true"));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OPTION_WECHAT_CONFIG_REQUIRED);
        verify(optionService, never()).updateValue(AuthenticationOptionKeys.WECHAT_AUTH_ENABLED, "true");
    }

    @Test
    void shouldRejectGithubEnableWhenClientIdIsMissing() throws Exception {
        assertMissingRequiredOptionRejectsEnable(
                AuthenticationOptionKeys.GITHUB_OAUTH_ENABLED,
                AuthenticationOptionKeys.GITHUB_CLIENT_ID,
                I18nMessageKeys.OPTION_GITHUB_CONFIG_REQUIRED);
    }

    @Test
    void shouldRejectDiscordEnableWhenClientIdIsMissing() throws Exception {
        assertMissingRequiredOptionRejectsEnable(
                AuthenticationOptionKeys.DISCORD_ENABLED,
                AuthenticationOptionKeys.DISCORD_CLIENT_ID,
                I18nMessageKeys.OPTION_DISCORD_CONFIG_REQUIRED);
    }

    @Test
    void shouldRejectOidcEnableWhenClientIdIsMissing() throws Exception {
        assertMissingRequiredOptionRejectsEnable(
                AuthenticationOptionKeys.OIDC_ENABLED,
                AuthenticationOptionKeys.OIDC_CLIENT_ID,
                I18nMessageKeys.OPTION_OIDC_CONFIG_REQUIRED);
    }

    @Test
    void shouldRejectEmailDomainRestrictionWhenWhitelistIsMissing() throws Exception {
        assertMissingRequiredOptionRejectsEnable(
                AuthenticationOptionKeys.EMAIL_DOMAIN_RESTRICTION_ENABLED,
                AuthenticationOptionKeys.EMAIL_DOMAIN_WHITELIST,
                I18nMessageKeys.OPTION_EMAIL_DOMAIN_WHITELIST_REQUIRED);
    }

    @Test
    void shouldRejectTelegramEnableWhenBotTokenIsMissing() throws Exception {
        assertMissingRequiredOptionRejectsEnable(
                AuthenticationOptionKeys.TELEGRAM_OAUTH_ENABLED,
                AuthenticationOptionKeys.TELEGRAM_BOT_TOKEN,
                I18nMessageKeys.OPTION_TELEGRAM_CONFIG_REQUIRED);
    }

    @Test
    void shouldRejectInvalidRatioBeforePersistence() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                RatioOptionKeys.IMAGE_RATIO, objectMapper.readTree("[]"));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OPTION_IMAGE_RATIO_INVALID);
        verify(optionService, never()).updateValue(RatioOptionKeys.IMAGE_RATIO, "[]");
    }

    @Test
    void shouldPersistValidRatioConfiguration() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                RatioOptionKeys.CREATE_CACHE_RATIO, objectMapper.readTree("{\"gpt-5\":1.25}"));

        assertThat(result.isAccepted()).isTrue();
        verify(optionService).updateValue(RatioOptionKeys.CREATE_CACHE_RATIO, "{\"gpt-5\":1.25}");
    }

    @Test
    void shouldRejectInvalidModelRequestRateLimitGroupBeforePersistence() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                ModelRequestRateLimitOptionKeys.GROUP, objectMapper.readTree("{\"vip\":[10]}"));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getMessageKey())
                .isEqualTo(I18nMessageKeys.OPTION_MODEL_REQUEST_RATE_LIMIT_GROUP_INVALID_LIMIT);
        assertThat(result.getParameters()).containsEntry("Group", "vip");
        verify(optionService, never()).updateValue(ModelRequestRateLimitOptionKeys.GROUP, "{\"vip\":[10]}");
    }

    @Test
    void shouldPersistGoCompatibleModelRequestRateLimitGroup() throws Exception {
        OptionService optionService = mock(OptionService.class);
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(
                ModelRequestRateLimitOptionKeys.GROUP, objectMapper.readTree("{\"vip\":[10,20,30]}"));

        assertThat(result.isAccepted()).isTrue();
        verify(optionService).updateValue(ModelRequestRateLimitOptionKeys.GROUP, "{\"vip\":[10,20,30]}");
    }

    private void assertMissingRequiredOptionRejectsEnable(String enabledKey,
                                                           String requiredKey,
                                                           String expectedMessageKey) throws Exception {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(requiredKey)).thenReturn(Optional.empty());
        SystemSettingCommandService service = new SystemSettingCommandService(
                optionService, objectMapper, mock(DefaultModelRatioProvider.class));

        OptionUpdateResult result = service.updateOption(enabledKey, objectMapper.readTree("true"));

        assertThat(result.isAccepted()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(expectedMessageKey);
        verify(optionService, never()).updateValue(enabledKey, "true");
    }

}
