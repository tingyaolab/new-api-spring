package com.tingyao.ai.newapi.domain.option;

import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.GeneralSettingOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.PasskeyOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.StatusCodeRangeOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OptionDefinitionCatalogTest {

    @Test
    void registersCurrentStatusCodeRuleKeysWithGoDefaults() {
        OptionDefinitionCatalog catalog = new OptionDefinitionCatalog();

        assertThat(catalog.findByKey(StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES)
                .orElseThrow().getDefaultValue()).isEqualTo("401");
        assertThat(catalog.findByKey(StatusCodeRangeOptionKeys.AUTOMATIC_RETRY_STATUS_CODES)
                .orElseThrow().getDefaultValue())
                .isEqualTo("100-199,300-399,401-407,409-499,500-503,505-523,525-599");
        assertThat(catalog.findByKey("AutomaticDisableStatusCodeRanges")).isEmpty();
    }

    @Test
    void registersCurrentDiscordOidcAndTelegramKeys() {
        OptionDefinitionCatalog catalog = new OptionDefinitionCatalog();

        assertThat(catalog.findByKey(AuthenticationOptionKeys.DISCORD_ENABLED).orElseThrow().getDefaultValue())
                .isEqualTo("false");
        assertThat(catalog.findByKey(AuthenticationOptionKeys.DISCORD_CLIENT_ID)).isPresent();
        assertThat(catalog.findByKey(AuthenticationOptionKeys.DISCORD_CLIENT_SECRET).orElseThrow().isSensitive())
                .isTrue();
        assertThat(catalog.findByKey(AuthenticationOptionKeys.OIDC_ENABLED).orElseThrow().getDefaultValue())
                .isEqualTo("false");
        assertThat(catalog.findByKey(AuthenticationOptionKeys.OIDC_CLIENT_SECRET).orElseThrow().isSensitive())
                .isTrue();
        assertThat(catalog.findByKey(AuthenticationOptionKeys.TELEGRAM_OAUTH_ENABLED).orElseThrow().getDefaultValue())
                .isEqualTo("false");
        assertThat(catalog.findByKey(AuthenticationOptionKeys.TELEGRAM_BOT_TOKEN).orElseThrow().isSensitive())
                .isTrue();
    }

    @Test
    void registersGoUptimeKumaKeysAndDefaultValue() {
        OptionDefinitionCatalog catalog = new OptionDefinitionCatalog();

        OptionDefinition enabledDefinition = catalog.findByKey(ConsoleOptionKeys.UPTIME_KUMA_ENABLED)
                .orElseThrow();
        assertThat(enabledDefinition.getDefaultValue()).isEqualTo("true");
        assertThat(enabledDefinition.getAllowedValues()).containsExactlyInAnyOrder("true", "false");
        assertThat(catalog.findByKey(ConsoleOptionKeys.UPTIME_KUMA_GROUPS)).isPresent();
        assertThat(catalog.findByKey("UptimeKumaEnabled")).isEmpty();
    }

    @Test
    void registersGoConsoleKeysAndPanelDefaults() {
        OptionDefinitionCatalog catalog = new OptionDefinitionCatalog();

        assertThat(catalog.findByKey(ConsoleOptionKeys.API_INFO)).isPresent();
        assertThat(catalog.findByKey(ConsoleOptionKeys.ANNOUNCEMENTS)).isPresent();
        assertThat(catalog.findByKey(ConsoleOptionKeys.FAQ)).isPresent();
        assertThat(catalog.findByKey(ConsoleOptionKeys.API_INFO_ENABLED).orElseThrow().getDefaultValue())
                .isEqualTo("true");
        assertThat(catalog.findByKey(ConsoleOptionKeys.ANNOUNCEMENTS_ENABLED).orElseThrow().getDefaultValue())
                .isEqualTo("true");
        assertThat(catalog.findByKey(ConsoleOptionKeys.FAQ_ENABLED).orElseThrow().getDefaultValue())
                .isEqualTo("true");
        assertThat(catalog.findByKey("ApiInfoEnabled")).isEmpty();
        assertThat(catalog.findByKey("AnnouncementsEnabled")).isEmpty();
        assertThat(catalog.findByKey("FAQEnabled")).isEmpty();
    }

    @Test
    void registersCurrentThemeKeyWithGoClassicDefault() {
        OptionDefinitionCatalog catalog = new OptionDefinitionCatalog();

        OptionDefinition themeDefinition = catalog.findByKey(ThemeOptionKeys.FRONTEND).orElseThrow();

        assertThat(themeDefinition.getDefaultValue()).isEqualTo(ThemeOptionKeys.DEFAULT_FRONTEND_THEME);
        assertThat(catalog.findByKey("Theme")).isEmpty();
    }

    @Test
    void registersCurrentPasskeyKeys() {
        OptionDefinitionCatalog catalog = new OptionDefinitionCatalog();

        assertThat(catalog.findByKey(PasskeyOptionKeys.ENABLED).orElseThrow().getDefaultValue()).isEqualTo("false");
        assertThat(catalog.findByKey(PasskeyOptionKeys.RP_DISPLAY_NAME)).isPresent();
        assertThat(catalog.findByKey(PasskeyOptionKeys.RP_ID)).isPresent();
        assertThat(catalog.findByKey(PasskeyOptionKeys.ORIGINS)).isPresent();
        assertThat(catalog.findByKey(PasskeyOptionKeys.ALLOW_INSECURE_ORIGIN)).isPresent();
        assertThat(catalog.findByKey(PasskeyOptionKeys.USER_VERIFICATION).orElseThrow().getDefaultValue())
                .isEqualTo(PasskeyOptionKeys.DEFAULT_USER_VERIFICATION);
        assertThat(catalog.findByKey(PasskeyOptionKeys.ATTACHMENT_PREFERENCE)).isPresent();
        assertThat(catalog.findByKey("PasskeyEnabled")).isEmpty();
    }

    @Test
    void registersCurrentGeneralSettingKeysWithGoDefaults() {
        OptionDefinitionCatalog catalog = new OptionDefinitionCatalog();

        assertThat(catalog.findByKey(GeneralSettingOptionKeys.DOCS_LINK).orElseThrow().getDefaultValue())
                .isEqualTo(GeneralSettingOptionKeys.DEFAULT_DOCS_LINK);
        assertThat(catalog.findByKey(GeneralSettingOptionKeys.PING_INTERVAL_ENABLED).orElseThrow().getDefaultValue())
                .isEqualTo(GeneralSettingOptionKeys.DEFAULT_PING_INTERVAL_ENABLED);
        assertThat(catalog.findByKey(GeneralSettingOptionKeys.PING_INTERVAL_SECONDS).orElseThrow().getDefaultValue())
                .isEqualTo(GeneralSettingOptionKeys.DEFAULT_PING_INTERVAL_SECONDS);
        assertThat(catalog.findByKey(GeneralSettingOptionKeys.QUOTA_DISPLAY_TYPE).orElseThrow().getDefaultValue())
                .isEqualTo(GeneralSettingOptionKeys.DEFAULT_QUOTA_DISPLAY_TYPE);
        assertThat(catalog.findByKey(GeneralSettingOptionKeys.CUSTOM_CURRENCY_SYMBOL).orElseThrow().getDefaultValue())
                .isEqualTo(GeneralSettingOptionKeys.DEFAULT_CUSTOM_CURRENCY_SYMBOL);
        assertThat(catalog.findByKey(GeneralSettingOptionKeys.CUSTOM_CURRENCY_EXCHANGE_RATE).orElseThrow().getDefaultValue())
                .isEqualTo(GeneralSettingOptionKeys.DEFAULT_CUSTOM_CURRENCY_EXCHANGE_RATE);
        assertThat(catalog.findByKey("QuotaDisplayType")).isEmpty();
        assertThat(catalog.findByKey("DocsLink")).isEmpty();
    }
}
