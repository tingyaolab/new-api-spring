package com.tingyao.ai.newapi.support.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplayConstants;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.GeneralSettingOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.LegalOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import com.tingyao.ai.newapi.support.status.console.ConsoleStatusContentResolver;
import com.tingyao.ai.newapi.support.status.passkey.PasskeyStatusSettingsResolver;
import com.tingyao.ai.newapi.support.status.passkey.model.PasskeyStatusSettings;
import com.tingyao.ai.newapi.infrastructure.persistence.auth.repository.CustomOAuthProviderRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
@Service
public class FrontendStatusService {

    private static final long START_TIME = Instant.now().getEpochSecond();

    private final NewApiProperties newApiProperties;
    private final SetupStateService setupStateService;
    private final OptionService optionService;
    private final ObjectMapper objectMapper;
    private final ConsoleStatusContentResolver consoleStatusContentResolver;
    private final PasskeyStatusSettingsResolver passkeyStatusSettingsResolver;
    private final CustomOAuthProviderRepository customOAuthProviderRepository;

    @Autowired
    public FrontendStatusService(NewApiProperties newApiProperties,
                                 SetupStateService setupStateService,
                                 OptionService optionService,
                                 ObjectMapper objectMapper,
                                 ConsoleStatusContentResolver consoleStatusContentResolver,
                                 PasskeyStatusSettingsResolver passkeyStatusSettingsResolver,
                                 CustomOAuthProviderRepository customOAuthProviderRepository) {
        this.newApiProperties = newApiProperties;
        this.setupStateService = setupStateService;
        this.optionService = optionService;
        this.objectMapper = objectMapper;
        this.consoleStatusContentResolver = consoleStatusContentResolver;
        this.passkeyStatusSettingsResolver = passkeyStatusSettingsResolver;
        this.customOAuthProviderRepository = customOAuthProviderRepository;
    }

    /** 保留既有状态服务单元测试的构造方式。 */
    public FrontendStatusService(NewApiProperties newApiProperties,
                                 SetupStateService setupStateService,
                                 OptionService optionService,
                                 ObjectMapper objectMapper,
                                 ConsoleStatusContentResolver consoleStatusContentResolver,
                                 PasskeyStatusSettingsResolver passkeyStatusSettingsResolver) {
        this(newApiProperties, setupStateService, optionService, objectMapper, consoleStatusContentResolver,
                passkeyStatusSettingsResolver, null);
    }

    public Map<String, Object> buildSetupData() {
        SetupStateSnapshot setupStateSnapshot = setupStateService.refreshSnapshot();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", setupStateSnapshot.isInitialized());
        if (setupStateSnapshot.isInitialized()) {
            data.put("root_init", false);
            data.put("database_type", "");
        } else {
            data.put("root_init", setupStateSnapshot.isRootUserExists());
            data.put("database_type", resolveDatabaseType());
        }
        return data;
    }

    public Map<String, Object> buildHealthData(String status) {
        SetupStateSnapshot setupStateSnapshot = setupStateService.getCurrentSnapshot();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", status);
        data.put("application", "new-api-spring");
        data.put("version", newApiProperties.getApp().getVersion());
        data.put("environment", newApiProperties.getApp().getEnvironment());
        data.put("datasourceEnabled", newApiProperties.getDatasource().isEnabled());
        data.put("redisEnabled", newApiProperties.getRedis().isEnabled());
        data.put("initialized", setupStateSnapshot.isInitialized());
        data.put("setupRecordExists", setupStateSnapshot.isSetupRecordExists());
        data.put("rootUserExists", setupStateSnapshot.isRootUserExists());
        data.put("optionDefinitionCount", optionService.getDefinitionCount());
        data.put("optionSnapshotSize", optionService.getCurrentSnapshot().getValues().size());
        data.put("timestamp", Instant.now().toString());
        return data;
    }

    public Map<String, Object> buildFrontendStatusData() {
        SetupStateSnapshot setupStateSnapshot = setupStateService.getCurrentSnapshot();
        OptionSnapshot optionSnapshot = optionService.getCurrentSnapshot();
        Map<String, Object> data = new LinkedHashMap<>();
        String quotaDisplayType = readString(optionSnapshot, GeneralSettingOptionKeys.QUOTA_DISPLAY_TYPE,
                GeneralSettingOptionKeys.DEFAULT_QUOTA_DISPLAY_TYPE);
        PasskeyStatusSettings passkeyStatusSettings = passkeyStatusSettingsResolver.resolve(optionSnapshot);

        data.put("version", newApiProperties.getApp().getVersion());
        data.put("start_time", START_TIME);
        data.put("email_verification", readBoolean(optionSnapshot, "EmailVerificationEnabled", false));
        data.put("github_oauth", readBoolean(optionSnapshot, "GitHubOAuthEnabled", false));
        data.put("github_client_id", readString(optionSnapshot, "GitHubClientId", ""));
        data.put("discord_oauth", readBoolean(optionSnapshot, AuthenticationOptionKeys.DISCORD_ENABLED, false));
        data.put("discord_client_id", readString(optionSnapshot, AuthenticationOptionKeys.DISCORD_CLIENT_ID, ""));
        data.put("linuxdo_oauth", readBoolean(optionSnapshot, "LinuxDOOAuthEnabled", false));
        data.put("linuxdo_client_id", readString(optionSnapshot, "LinuxDOClientId", ""));
        data.put("linuxdo_minimum_trust_level", readInt(optionSnapshot, "LinuxDOMinimumTrustLevel", 0));
        data.put("telegram_oauth", readBoolean(optionSnapshot, "TelegramOAuthEnabled", false));
        data.put("telegram_bot_name", readString(optionSnapshot, "TelegramBotName", ""));
        data.put("theme", readString(optionSnapshot,
                ThemeOptionKeys.FRONTEND, ThemeOptionKeys.DEFAULT_FRONTEND_THEME));
        data.put("system_name", readString(optionSnapshot, "SystemName", "New API"));
        data.put("logo", readString(optionSnapshot, "Logo", ""));
        data.put("footer_html", readString(optionSnapshot, "Footer", ""));
        data.put("wechat_qrcode", readString(optionSnapshot, "WeChatAccountQRCodeImageURL", ""));
        data.put("wechat_login", readBoolean(optionSnapshot, "WeChatAuthEnabled", false));
        data.put("server_address", readString(optionSnapshot, "ServerAddress", ""));
        data.put("turnstile_check", readBoolean(optionSnapshot, "TurnstileCheckEnabled", false));
        data.put("turnstile_site_key", readString(optionSnapshot, "TurnstileSiteKey", ""));
        data.put("docs_link", readString(optionSnapshot, GeneralSettingOptionKeys.DOCS_LINK,
                GeneralSettingOptionKeys.DEFAULT_DOCS_LINK));
        data.put("quota_per_unit", readInt(optionSnapshot, "QuotaPerUnit", (int) BillingDisplayConstants.DEFAULT_QUOTA_PER_UNIT));
        data.put("display_in_currency", !BillingDisplayConstants.DISPLAY_TYPE_TOKENS.equals(quotaDisplayType));
        data.put("quota_display_type", quotaDisplayType);
        data.put("custom_currency_symbol", readString(optionSnapshot, GeneralSettingOptionKeys.CUSTOM_CURRENCY_SYMBOL,
                GeneralSettingOptionKeys.DEFAULT_CUSTOM_CURRENCY_SYMBOL));
        data.put("custom_currency_exchange_rate", readDouble(optionSnapshot,
                GeneralSettingOptionKeys.CUSTOM_CURRENCY_EXCHANGE_RATE,
                Double.parseDouble(GeneralSettingOptionKeys.DEFAULT_CUSTOM_CURRENCY_EXCHANGE_RATE)));
        data.put("enable_batch_update", readBoolean(optionSnapshot, "BatchUpdateEnabled", false));
        data.put("enable_drawing", readBoolean(optionSnapshot, "DrawingEnabled", true));
        data.put("enable_task", readBoolean(optionSnapshot, "TaskEnabled", true));
        data.put("enable_data_export", readBoolean(optionSnapshot, "DataExportEnabled", false));
        data.put("data_export_default_time", readString(optionSnapshot, "DataExportDefaultTime", "30d"));
        data.put("default_collapse_sidebar", readBoolean(optionSnapshot, "DefaultCollapseSidebar", false));
        data.put("mj_notify_enabled", readBoolean(optionSnapshot, "MjNotifyEnabled", false));
        data.put("chats", readJsonArray(optionSnapshot, "Chats", List.of()));
        data.put("demo_site_enabled", readBoolean(optionSnapshot, "DemoSiteEnabled", false));
        data.put("self_use_mode_enabled", readBoolean(optionSnapshot, "SelfUseModeEnabled", false));
        data.put("register_enabled", readBoolean(optionSnapshot, "RegisterEnabled", true));
        data.put("password_login_enabled", readBoolean(optionSnapshot, "PasswordLoginEnabled", true));
        data.put("password_register_enabled", readBoolean(optionSnapshot, "PasswordRegisterEnabled", true));
        data.put("default_use_auto_group", readBoolean(optionSnapshot, "DefaultUseAutoGroup", true));
        data.put("usd_exchange_rate", readDouble(optionSnapshot, "USDExchangeRate", BillingDisplayConstants.DEFAULT_USD_EXCHANGE_RATE));
        data.put("price", readDouble(optionSnapshot, "Price", 0.0D));
        data.put("stripe_unit_price", readDouble(optionSnapshot, "StripeUnitPrice", 0.0D));
        boolean apiInfoEnabled = readBoolean(optionSnapshot, ConsoleOptionKeys.API_INFO_ENABLED, true);
        boolean announcementsEnabled = readBoolean(optionSnapshot, ConsoleOptionKeys.ANNOUNCEMENTS_ENABLED, true);
        boolean faqEnabled = readBoolean(optionSnapshot, ConsoleOptionKeys.FAQ_ENABLED, true);
        data.put("api_info_enabled", apiInfoEnabled);
        data.put("uptime_kuma_enabled",
                readBoolean(optionSnapshot, ConsoleOptionKeys.UPTIME_KUMA_ENABLED, true));
        data.put("announcements_enabled", announcementsEnabled);
        data.put("faq_enabled", faqEnabled);
        data.put("HeaderNavModules", readString(optionSnapshot, "HeaderNavModules", ""));
        data.put("SidebarModulesAdmin", readString(optionSnapshot, "SidebarModulesAdmin", ""));
        data.put("oidc_enabled", readBoolean(optionSnapshot, AuthenticationOptionKeys.OIDC_ENABLED, false));
        data.put("oidc_client_id", readString(optionSnapshot, AuthenticationOptionKeys.OIDC_CLIENT_ID, ""));
        data.put("oidc_authorization_endpoint", readString(optionSnapshot,
                AuthenticationOptionKeys.OIDC_AUTHORIZATION_ENDPOINT, ""));
        data.put("passkey_login", passkeyStatusSettings.isEnabled());
        data.put("passkey_display_name", passkeyStatusSettings.getDisplayName());
        data.put("passkey_rp_id", passkeyStatusSettings.getRelyingPartyId());
        data.put("passkey_origins", passkeyStatusSettings.getOrigins());
        data.put("passkey_allow_insecure", passkeyStatusSettings.isAllowInsecureOrigin());
        data.put("passkey_user_verification", passkeyStatusSettings.getUserVerification());
        data.put("passkey_attachment", passkeyStatusSettings.getAttachmentPreference());
        data.put("setup", setupStateSnapshot.isInitialized());
        data.put("user_agreement_enabled", hasRawValue(optionSnapshot, LegalOptionKeys.USER_AGREEMENT));
        data.put("privacy_policy_enabled", hasRawValue(optionSnapshot, LegalOptionKeys.PRIVACY_POLICY));
        data.put("checkin_enabled", readBoolean(optionSnapshot, "checkin_setting.enabled", false));
        data.put("custom_oauth_providers", (customOAuthProviderRepository == null ? List.<com.tingyao.ai.newapi.infrastructure.persistence.auth.entity.CustomOAuthProviderEntity>of()
                : customOAuthProviderRepository.findEnabled()).stream()
                .map(provider -> Map.<String, Object>of(
                        "id", provider.getId(), "name", provider.getName(), "slug", provider.getSlug(),
                        "icon", provider.getIcon(), "client_id", provider.getClientId(),
                        "authorization_endpoint", provider.getAuthorizationEndpoint(), "scopes", provider.getScopes()))
                .toList());

        if (apiInfoEnabled) {
            data.put("api_info", consoleStatusContentResolver.resolveApiInfo(optionSnapshot));
        }
        if (announcementsEnabled) {
            data.put("announcements", consoleStatusContentResolver.resolveAnnouncements(optionSnapshot));
        }
        if (faqEnabled) {
            data.put("faq", consoleStatusContentResolver.resolveFaq(optionSnapshot));
        }
        return data;
    }

    private String resolveDatabaseType() {
        String datasourceUrl = newApiProperties.getDatasource().getUrl();
        if (datasourceUrl == null || datasourceUrl.isBlank()) {
            return newApiProperties.getDatasource().isEnabled() ? "mysql" : "";
        }
        String normalizedUrl = datasourceUrl.toLowerCase();
        if (normalizedUrl.startsWith("jdbc:mysql:")) {
            return "mysql";
        }
        if (normalizedUrl.startsWith("jdbc:postgresql:")) {
            return "postgres";
        }
        if (normalizedUrl.startsWith("jdbc:sqlite:")) {
            return "sqlite";
        }
        return "mysql";
    }

    private String readString(OptionSnapshot optionSnapshot, String key, String defaultValue) {
        String value = optionSnapshot.get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value.trim();
    }

    private boolean readBoolean(OptionSnapshot optionSnapshot, String key, boolean defaultValue) {
        String value = optionSnapshot.get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return "true".equalsIgnoreCase(value.trim()) || "1".equals(value.trim());
    }

    /** Go 法律文本开关仅判断原始字符串是否为空。 */
    private boolean hasRawValue(OptionSnapshot optionSnapshot, String key) {
        String value = optionSnapshot.get(key);
        return value != null && !value.isEmpty();
    }

    private int readInt(OptionSnapshot optionSnapshot, String key, int defaultValue) {
        String value = optionSnapshot.get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }

    private double readDouble(OptionSnapshot optionSnapshot, String key, double defaultValue) {
        String value = optionSnapshot.get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }

    private Object readJsonArray(OptionSnapshot optionSnapshot, String key, Object defaultValue) {
        String value = optionSnapshot.get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            JsonNode jsonNode = objectMapper.readTree(value);
            if (jsonNode.isArray()) {
                return objectMapper.convertValue(jsonNode, List.class);
            }
            return defaultValue;
        } catch (Exception exception) {
            return defaultValue;
        }
    }
}
