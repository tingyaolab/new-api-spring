package com.tingyao.ai.newapi.domain.option;

import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.GeneralSettingOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.GroupRatioSettingOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.ModelRequestRateLimitOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.PasskeyOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.StatusCodeRangeOptionKeys;
import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
public class OptionDefinitionCatalog {

    private final Map<String, OptionDefinition> definitions = new LinkedHashMap<>();

    public OptionDefinitionCatalog() {
        register(OptionDefinition.builder("SystemName")
                .envKey("NEWAPI_SYSTEM_NAME")
                .defaultValue("New API")
                .description("System display name")
                .build());

        register(OptionDefinition.builder(ThemeOptionKeys.FRONTEND)
                .defaultValue(ThemeOptionKeys.DEFAULT_FRONTEND_THEME)
                .description("Active frontend theme")
                .build());

        register(OptionDefinition.builder("ServerAddress")
                .defaultValue("")
                .description("Public server address used for callback and passkey origin fallback")
                .build());

        registerSmtpSettings();

        register(OptionDefinition.builder("RegisterEnabled")
                .envKey("NEWAPI_REGISTER_ENABLED")
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether user registration is enabled")
                .build());

        register(OptionDefinition.builder("PasswordLoginEnabled")
                .envKey("NEWAPI_PASSWORD_LOGIN_ENABLED")
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether password login is enabled")
                .build());

        register(OptionDefinition.builder("PasswordRegisterEnabled")
                .envKey("NEWAPI_PASSWORD_REGISTER_ENABLED")
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether password register is enabled")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.GITHUB_OAUTH_ENABLED)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether GitHub OAuth login and binding are enabled")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.GITHUB_CLIENT_ID)
                .defaultValue("")
                .description("GitHub OAuth client ID")
                .build());

        register(OptionDefinition.builder("GitHubClientSecret")
                .sensitive(true)
                .description("GitHub OAuth client secret")
                .build());

        registerDiscordSettings();
        registerOidcSettings();

        register(OptionDefinition.builder(AuthenticationOptionKeys.LINUX_DO_OAUTH_ENABLED)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether LinuxDO OAuth login and binding are enabled")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.LINUX_DO_CLIENT_ID)
                .defaultValue("")
                .description("LinuxDO OAuth client ID")
                .build());

        register(OptionDefinition.builder("LinuxDOClientSecret")
                .sensitive(true)
                .description("LinuxDO OAuth client secret")
                .build());

        register(OptionDefinition.builder("LinuxDOMinimumTrustLevel")
                .defaultValue("0")
                .description("Minimum LinuxDO trust level allowed to sign in")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.WECHAT_AUTH_ENABLED)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether WeChat login and binding are enabled")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.WECHAT_SERVER_ADDRESS)
                .defaultValue("")
                .description("WeChat identity relay server address")
                .build());

        register(OptionDefinition.builder("WeChatServerToken")
                .sensitive(true)
                .description("WeChat identity relay authorization token")
                .build());

        register(OptionDefinition.builder("WeChatAccountQRCodeImageURL")
                .defaultValue("")
                .description("WeChat account QR code image URL exposed to frontend")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.TELEGRAM_OAUTH_ENABLED)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether Telegram OAuth login and binding are enabled")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.TELEGRAM_BOT_TOKEN)
                .sensitive(true)
                .description("Telegram bot token")
                .build());

        register(OptionDefinition.builder("TelegramBotName")
                .defaultValue("")
                .description("Telegram bot name exposed to frontend")
                .build());

        register(OptionDefinition.builder("EmailVerificationEnabled")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether registration requires email verification")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.EMAIL_DOMAIN_RESTRICTION_ENABLED)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether email verification enforces a domain whitelist")
                .build());

        register(OptionDefinition.builder("EmailAliasRestrictionEnabled")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether email verification rejects alias characters")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.EMAIL_DOMAIN_WHITELIST)
                .defaultValue("gmail.com,163.com,126.com,qq.com,outlook.com,hotmail.com,icloud.com,yahoo.com,foxmail.com")
                .description("Comma-separated email domains allowed for verification")
                .build());

        register(OptionDefinition.builder("DefaultUserGroup")
                .envKey("NEWAPI_DEFAULT_USER_GROUP")
                .defaultValue("default")
                .description("Default user group")
                .build());

        register(OptionDefinition.builder("QuotaForNewUser")
                .defaultValue("0")
                .description("Quota granted to a newly registered user")
                .build());

        register(OptionDefinition.builder("QuotaForInviter")
                .defaultValue("0")
                .description("Affiliate quota granted to an inviter")
                .build());

        register(OptionDefinition.builder("QuotaForInvitee")
                .defaultValue("0")
                .description("Quota granted to a user registered with an affiliate code")
                .build());

        register(OptionDefinition.builder("DefaultUseAutoGroup")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether generated default tokens use the auto group")
                .build());

        register(OptionDefinition.builder("checkin_setting.enabled")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether daily check-in is enabled")
                .build());

        register(OptionDefinition.builder("checkin_setting.min_quota")
                .defaultValue("1000")
                .description("Minimum quota awarded by daily check-in")
                .build());

        register(OptionDefinition.builder("checkin_setting.max_quota")
                .defaultValue("10000")
                .description("Maximum quota awarded by daily check-in")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.TURNSTILE_CHECK_ENABLED)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether Cloudflare Turnstile checks are enabled")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.TURNSTILE_SITE_KEY)
                .defaultValue("")
                .description("Cloudflare Turnstile site key exposed to frontend")
                .build());

        register(OptionDefinition.builder("TurnstileSecretKey")
                .sensitive(true)
                .description("Cloudflare Turnstile secret key")
                .build());

        registerPasskeySettings();
        registerConsoleSettings();
        registerGeneralSettings();
        registerMockTopupSettings();
        registerEpaySettings();

        // auto 分组按数组顺序路由；仅用户可用分组会参与实际选择。
        register(OptionDefinition.builder("AutoGroups")
                .envKey("NEWAPI_AUTO_GROUPS")
                .defaultValue("[\"default\"]")
                .description("JSON array defining ordered auto routing groups")
                .build());

        register(OptionDefinition.builder(GroupRatioSettingOptionKeys.GROUP_SPECIAL_USABLE_GROUP)
                .defaultValue("{}")
                .description("JSON map defining user-group-specific usable group overrides")
                .build());

        register(OptionDefinition.builder(GroupRatioSettingOptionKeys.GROUP_GROUP_RATIO)
                .defaultValue("{\"vip\":{\"edit_this\":0.9}}")
                .description("JSON map defining user-group-specific group ratio overrides")
                .build());

        register(OptionDefinition.builder("SelfUseModeEnabled")
                .envKey("NEWAPI_SELF_USE_MODE_ENABLED")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether self-use mode is enabled")
                .build());

        register(OptionDefinition.builder("DemoSiteEnabled")
                .envKey("NEWAPI_DEMO_SITE_ENABLED")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether demo site mode is enabled")
                .build());

        register(OptionDefinition.builder("StreamUsageMissingPolicy")
                .envKey("NEWAPI_STREAM_USAGE_MISSING_POLICY")
                .defaultValue("estimate")
                .allowedValues(Set.of("refund", "estimate"))
                .description("How to settle completed stream requests without usage")
                .build());

        register(OptionDefinition.builder("MaxRequestBodyMB")
                .envKey("NEWAPI_MAX_REQUEST_BODY_MB")
                .defaultValue("128")
                .description("Maximum relay request body size in MB")
                .build());

        registerPerformanceSettings();

        register(OptionDefinition.builder("MaxTokensLimit")
                .envKey("NEWAPI_MAX_TOKENS_LIMIT")
                .defaultValue("32768")
                .description("Maximum relay completion token limit")
                .build());

        // 用户额度预警的全局默认阈值，用户可通过 setting 覆盖。
        register(OptionDefinition.builder("QuotaRemindThreshold")
                .defaultValue("1000")
                .description("Default quota warning threshold")
                .build());

        register(OptionDefinition.builder(ModelRequestRateLimitOptionKeys.ENABLED)
                .envKey("NEWAPI_MODEL_REQUEST_RATE_LIMIT_ENABLED")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether relay model request rate limit is enabled")
                .build());

        register(OptionDefinition.builder(ModelRequestRateLimitOptionKeys.DURATION_MINUTES)
                .envKey("NEWAPI_MODEL_REQUEST_RATE_LIMIT_DURATION_MINUTES")
                .defaultValue("1")
                .description("Model request rate limit window in minutes")
                .build());

        register(OptionDefinition.builder(ModelRequestRateLimitOptionKeys.TOTAL_COUNT)
                .envKey("NEWAPI_MODEL_REQUEST_RATE_LIMIT_COUNT")
                .defaultValue("0")
                .description("Maximum relay requests in one window, 0 means unlimited")
                .build());

        register(OptionDefinition.builder(ModelRequestRateLimitOptionKeys.SUCCESS_COUNT)
                .envKey("NEWAPI_MODEL_REQUEST_RATE_LIMIT_SUCCESS_COUNT")
                .defaultValue("1000")
                .description("Maximum successful relay requests in one window")
                .build());

        register(OptionDefinition.builder(ModelRequestRateLimitOptionKeys.GROUP)
                .envKey("NEWAPI_MODEL_REQUEST_RATE_LIMIT_GROUP")
                .defaultValue("{}")
                .description("JSON map of group request limits, value format is [total, success]")
                .build());

        register(OptionDefinition.builder("ModelRatio")
                .envKey("NEWAPI_MODEL_RATIO")
                .defaultValue("{}")
                .description("JSON map of model billing ratios")
                .build());

        register(OptionDefinition.builder("ModelPrice")
                .envKey("NEWAPI_MODEL_PRICE")
                .defaultValue("{}")
                .description("JSON map of fixed model prices in dollars per request")
                .build());

        register(OptionDefinition.builder("GroupRatio")
                .envKey("NEWAPI_GROUP_RATIO")
                .defaultValue("{\"default\":1,\"vip\":1,\"svip\":1}")
                .description("JSON map of group billing ratios")
                .build());

        register(OptionDefinition.builder("CompletionRatio")
                .envKey("NEWAPI_COMPLETION_RATIO")
                .defaultValue("{}")
                .description("JSON map of completion token billing ratios")
                .build());

        register(OptionDefinition.builder("CacheRatio")
                .envKey("NEWAPI_CACHE_RATIO")
                .defaultValue("{}")
                .description("JSON map of cache read token billing ratios")
                .build());

        register(OptionDefinition.builder("CreateCacheRatio")
                .envKey("NEWAPI_CREATE_CACHE_RATIO")
                .defaultValue("{}")
                .description("JSON map of cache creation token billing ratios")
                .build());

        register(OptionDefinition.builder("ImageRatio")
                .envKey("NEWAPI_IMAGE_RATIO")
                .defaultValue("{}")
                .description("JSON map of image token billing ratios")
                .build());

        register(OptionDefinition.builder("AudioRatio")
                .envKey("NEWAPI_AUDIO_RATIO")
                .defaultValue("{}")
                .description("JSON map of audio input token billing ratios")
                .build());

        register(OptionDefinition.builder("AudioCompletionRatio")
                .envKey("NEWAPI_AUDIO_COMPLETION_RATIO")
                .defaultValue("{}")
                .description("JSON map of audio output token billing ratios")
                .build());

        register(OptionDefinition.builder("tool_price_setting")
                .envKey("NEWAPI_TOOL_PRICE_SETTING")
                .defaultValue("{}")
                .description("JSON map of tool surcharge prices in dollars per thousand calls")
                .build());

        register(OptionDefinition.builder("billing_setting.billing_mode")
                .envKey("NEWAPI_BILLING_MODE")
                .defaultValue("{}")
                .description("JSON map of model billing modes")
                .build());

        register(OptionDefinition.builder("billing_setting.billing_expr")
                .envKey("NEWAPI_BILLING_EXPR")
                .defaultValue("{}")
                .description("JSON map of model tiered billing expressions")
                .build());

        register(OptionDefinition.builder("DataExportEnabled")
                .envKey("NEWAPI_DATA_EXPORT_ENABLED")
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether quota aggregation export is enabled")
                .build());

        register(OptionDefinition.builder("DataExportInterval")
                .envKey("NEWAPI_DATA_EXPORT_INTERVAL")
                .defaultValue("5")
                .description("Quota aggregation flush interval in minutes")
                .build());

        register(OptionDefinition.builder("BatchUpdateEnabled")
                .envKey("BATCH_UPDATE_ENABLED")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether non-critical usage counters are updated in batches")
                .build());

        register(OptionDefinition.builder("BatchUpdateInterval")
                .envKey("BATCH_UPDATE_INTERVAL")
                .defaultValue("5")
                .description("Usage counter batch update interval in seconds")
                .build());

        register(OptionDefinition.builder("CheckSensitiveEnabled")
                .envKey("NEWAPI_CHECK_SENSITIVE_ENABLED")
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether sensitive word checking is enabled")
                .build());

        register(OptionDefinition.builder("CheckSensitiveOnPromptEnabled")
                .envKey("NEWAPI_CHECK_SENSITIVE_ON_PROMPT_ENABLED")
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether prompt sensitive word checking is enabled")
                .build());

        register(OptionDefinition.builder("StopOnSensitiveEnabled")
                .envKey("NEWAPI_STOP_ON_SENSITIVE_ENABLED")
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether relay should stop when sensitive words are detected")
                .build());

        register(OptionDefinition.builder("SensitiveWords")
                .envKey("NEWAPI_SENSITIVE_WORDS")
                .defaultValue("test_sensitive")
                .description("Newline-separated sensitive words")
                .build());

        // 自动禁用总开关，对齐 Go operation_setting.AutomaticDisableChannelEnabled
        register(OptionDefinition.builder("AutomaticDisableChannelEnabled")
                .envKey("NEWAPI_AUTOMATIC_DISABLE_CHANNEL_ENABLED")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether upstream failures can auto disable channels")
                .build());

        // 自动禁用关键字，换行分隔，命中 err 小写文本时禁用
        register(OptionDefinition.builder("AutomaticDisableKeywords")
                .envKey("NEWAPI_AUTOMATIC_DISABLE_KEYWORDS")
                .defaultValue("")
                .description("Newline-separated keywords that trigger channel auto disable")
                .build());

        // 自动禁用状态码范围，逗号分隔，支持 401,500-503 形式；默认 401
        register(OptionDefinition.builder(StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES)
                .envKey("NEWAPI_AUTOMATIC_DISABLE_STATUS_CODES")
                .defaultValue("401")
                .description("Comma-separated status codes or ranges that trigger channel auto disable")
                .build());

        register(OptionDefinition.builder("ExposeRatioEnabled")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether anonymous clients may read the public ratio export")
                .build());

        // 自动重试状态码范围，默认值与 Go 历史重试规则保持一致
        register(OptionDefinition.builder(StatusCodeRangeOptionKeys.AUTOMATIC_RETRY_STATUS_CODES)
                .envKey("NEWAPI_AUTOMATIC_RETRY_STATUS_CODES")
                .defaultValue("100-199,300-399,401-407,409-499,500-503,505-523,525-599")
                .description("Comma-separated status codes or ranges that trigger relay retry")
                .build());

        // 自动恢复总开关，对齐 Go operation_setting.AutomaticEnableChannelEnabled
        // 仅在渠道测试成功且当前状态为 auto_disabled 时触发恢复
        register(OptionDefinition.builder("AutomaticEnableChannelEnabled")
                .envKey("NEWAPI_AUTOMATIC_ENABLE_CHANNEL_ENABLED")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether auto-disabled channels can be re-enabled by successful channel test")
                .build());

        register(OptionDefinition.builder("SessionSecret")
                .envKey("SESSION_SECRET")
                .sensitive(true)
                .description("Session secret from environment")
                .build());

        register(OptionDefinition.builder("CryptoSecret")
                .envKey("CRYPTO_SECRET")
                .sensitive(true)
                .description("Crypto secret from environment")
                .build());

        register(OptionDefinition.builder("RedisConnString")
                .envKey("REDIS_CONN_STRING")
                .sensitive(true)
                .description("Redis connection string from environment")
                .build());
    }

    public Collection<OptionDefinition> getDefinitions() {
        return definitions.values();
    }

    public Optional<OptionDefinition> findByKey(String key) {
        return Optional.ofNullable(definitions.get(key));
    }

    public int size() {
        return definitions.size();
    }

    public boolean contains(String key) {
        return definitions.containsKey(key);
    }

    private void registerPerformanceSettings() {
        register(OptionDefinition.builder("performance_setting.disk_cache_enabled")
                .envKey("NEWAPI_PERFORMANCE_DISK_CACHE_ENABLED")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether request body disk cache is enabled")
                .build());

        register(OptionDefinition.builder("performance_setting.disk_cache_threshold_mb")
                .envKey("NEWAPI_PERFORMANCE_DISK_CACHE_THRESHOLD_MB")
                .defaultValue("10")
                .description("Request body size threshold in MB for disk cache")
                .build());

        register(OptionDefinition.builder("performance_setting.disk_cache_max_size_mb")
                .envKey("NEWAPI_PERFORMANCE_DISK_CACHE_MAX_SIZE_MB")
                .defaultValue("1024")
                .description("Maximum request body disk cache size in MB")
                .build());

        register(OptionDefinition.builder("performance_setting.disk_cache_path")
                .envKey("NEWAPI_PERFORMANCE_DISK_CACHE_PATH")
                .defaultValue("")
                .description("Base directory for request body disk cache, empty uses system temp")
                .build());

        register(OptionDefinition.builder("performance_setting.monitor_enabled")
                .envKey("NEWAPI_PERFORMANCE_MONITOR_ENABLED")
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether performance monitor is enabled")
                .build());

        register(OptionDefinition.builder("performance_setting.monitor_cpu_threshold")
                .envKey("NEWAPI_PERFORMANCE_MONITOR_CPU_THRESHOLD")
                .defaultValue("90")
                .description("CPU usage threshold percent for performance monitor")
                .build());

        register(OptionDefinition.builder("performance_setting.monitor_memory_threshold")
                .envKey("NEWAPI_PERFORMANCE_MONITOR_MEMORY_THRESHOLD")
                .defaultValue("90")
                .description("Memory usage threshold percent for performance monitor")
                .build());

        register(OptionDefinition.builder("performance_setting.monitor_disk_threshold")
                .envKey("NEWAPI_PERFORMANCE_MONITOR_DISK_THRESHOLD")
                .defaultValue("95")
                .description("Disk usage threshold percent for performance monitor")
                .build());
    }

    private void registerConsoleSettings() {
        register(OptionDefinition.builder(ConsoleOptionKeys.API_INFO)
                .description("JSON array defining API information dashboard entries")
                .build());

        register(OptionDefinition.builder(ConsoleOptionKeys.ANNOUNCEMENTS)
                .description("JSON array defining dashboard announcements")
                .build());

        register(OptionDefinition.builder(ConsoleOptionKeys.FAQ)
                .description("JSON array defining dashboard FAQ entries")
                .build());

        register(OptionDefinition.builder(ConsoleOptionKeys.API_INFO_ENABLED)
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether the API information dashboard panel is enabled")
                .build());

        register(OptionDefinition.builder(ConsoleOptionKeys.UPTIME_KUMA_ENABLED)
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether the Uptime Kuma dashboard panel is enabled")
                .build());

        register(OptionDefinition.builder(ConsoleOptionKeys.UPTIME_KUMA_GROUPS)
                .description("JSON array defining Uptime Kuma status page groups")
                .build());

        register(OptionDefinition.builder(ConsoleOptionKeys.ANNOUNCEMENTS_ENABLED)
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether the announcements dashboard panel is enabled")
                .build());

        register(OptionDefinition.builder(ConsoleOptionKeys.FAQ_ENABLED)
                .defaultValue("true")
                .allowedValues(Set.of("true", "false"))
                .description("Whether the FAQ dashboard panel is enabled")
                .build());
    }

    private void registerSmtpSettings() {
        register(OptionDefinition.builder("SMTPServer")
                .defaultValue("")
                .description("SMTP server hostname")
                .build());

        register(OptionDefinition.builder("SMTPPort")
                .defaultValue("587")
                .description("SMTP server port")
                .build());

        register(OptionDefinition.builder("SMTPAccount")
                .defaultValue("")
                .description("SMTP authentication account")
                .build());

        register(OptionDefinition.builder("SMTPFrom")
                .defaultValue("")
                .description("SMTP sender address, defaults to account when blank")
                .build());

        register(OptionDefinition.builder("SMTPToken")
                .sensitive(true)
                .description("SMTP authentication password or token")
                .build());

        register(OptionDefinition.builder("SMTPSSLEnabled")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether SMTP uses implicit SSL or TLS")
                .build());

        register(OptionDefinition.builder("SMTPStartTLSEnabled")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether SMTP requires STARTTLS")
                .build());

        register(OptionDefinition.builder("SMTPInsecureSkipVerify")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether SMTP TLS certificate validation is skipped")
                .build());

        register(OptionDefinition.builder("SMTPForceAuthLogin")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether SMTP forces AUTH LOGIN")
                .build());
    }

    private void registerDiscordSettings() {
        register(OptionDefinition.builder(AuthenticationOptionKeys.DISCORD_ENABLED)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether Discord OAuth login and binding are enabled")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.DISCORD_CLIENT_ID)
                .defaultValue("")
                .description("Discord OAuth client ID")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.DISCORD_CLIENT_SECRET)
                .sensitive(true)
                .description("Discord OAuth client secret")
                .build());
    }

    private void registerOidcSettings() {
        register(OptionDefinition.builder(AuthenticationOptionKeys.OIDC_ENABLED)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether OIDC login and binding are enabled")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.OIDC_CLIENT_ID)
                .defaultValue("")
                .description("OIDC client ID")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.OIDC_CLIENT_SECRET)
                .sensitive(true)
                .description("OIDC client secret")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.OIDC_WELL_KNOWN)
                .defaultValue("")
                .description("OIDC well-known discovery URL")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.OIDC_AUTHORIZATION_ENDPOINT)
                .defaultValue("")
                .description("OIDC authorization endpoint")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.OIDC_TOKEN_ENDPOINT)
                .defaultValue("")
                .description("OIDC token endpoint")
                .build());

        register(OptionDefinition.builder(AuthenticationOptionKeys.OIDC_USER_INFO_ENDPOINT)
                .defaultValue("")
                .description("OIDC user-info endpoint")
                .build());
    }

    private void registerPasskeySettings() {
        register(OptionDefinition.builder(PasskeyOptionKeys.ENABLED)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether WebAuthn passkey login is enabled")
                .build());

        register(OptionDefinition.builder(PasskeyOptionKeys.RP_DISPLAY_NAME)
                .defaultValue("")
                .description("Passkey relying party display name")
                .build());

        register(OptionDefinition.builder(PasskeyOptionKeys.RP_ID)
                .defaultValue("")
                .description("Passkey relying party identifier")
                .build());

        register(OptionDefinition.builder(PasskeyOptionKeys.ORIGINS)
                .defaultValue("")
                .description("Comma-separated allowed passkey origins")
                .build());

        register(OptionDefinition.builder(PasskeyOptionKeys.ALLOW_INSECURE_ORIGIN)
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether HTTP passkey origins are allowed")
                .build());

        register(OptionDefinition.builder(PasskeyOptionKeys.USER_VERIFICATION)
                .defaultValue(PasskeyOptionKeys.DEFAULT_USER_VERIFICATION)
                .allowedValues(Set.of("required", "preferred", "discouraged"))
                .description("Passkey user verification requirement")
                .build());

        register(OptionDefinition.builder(PasskeyOptionKeys.ATTACHMENT_PREFERENCE)
                .defaultValue("")
                .allowedValues(Set.of("", "platform", "cross-platform"))
                .description("Preferred passkey authenticator attachment")
                .build());
    }

    private void registerMockTopupSettings() {
        register(OptionDefinition.builder("payment_setting.mock_enabled")
                .defaultValue("false")
                .allowedValues(Set.of("true", "false"))
                .description("Whether local mock payment is enabled")
                .build());

        register(OptionDefinition.builder("payment_setting.mock_min_topup")
                .defaultValue("1")
                .description("Minimum mock topup amount in base display currency")
                .build());

        register(OptionDefinition.builder("payment_setting.mock_unit_price")
                .defaultValue("1.00")
                .description("Mock payment unit price")
                .build());

        register(OptionDefinition.builder("payment_setting.mock_group_ratio")
                .defaultValue("{\"default\":1}")
                .description("JSON map of mock topup group ratios")
                .build());

        register(OptionDefinition.builder("payment_setting.mock_amount_discount")
                .defaultValue("{}")
                .description("JSON map of mock topup amount discounts")
                .build());
    }

    private void registerGeneralSettings() {
        register(OptionDefinition.builder(GeneralSettingOptionKeys.DOCS_LINK)
                .defaultValue(GeneralSettingOptionKeys.DEFAULT_DOCS_LINK)
                .description("Documentation link exposed to frontend")
                .build());

        register(OptionDefinition.builder(GeneralSettingOptionKeys.PING_INTERVAL_ENABLED)
                .defaultValue(GeneralSettingOptionKeys.DEFAULT_PING_INTERVAL_ENABLED)
                .allowedValues(Set.of("true", "false"))
                .description("Whether keep-alive ping is enabled")
                .build());

        register(OptionDefinition.builder(GeneralSettingOptionKeys.PING_INTERVAL_SECONDS)
                .defaultValue(GeneralSettingOptionKeys.DEFAULT_PING_INTERVAL_SECONDS)
                .description("Keep-alive ping interval in seconds")
                .build());

        register(OptionDefinition.builder(GeneralSettingOptionKeys.QUOTA_DISPLAY_TYPE)
                .defaultValue(GeneralSettingOptionKeys.DEFAULT_QUOTA_DISPLAY_TYPE)
                .description("Quota display type")
                .build());

        register(OptionDefinition.builder(GeneralSettingOptionKeys.CUSTOM_CURRENCY_SYMBOL)
                .defaultValue(GeneralSettingOptionKeys.DEFAULT_CUSTOM_CURRENCY_SYMBOL)
                .description("Custom quota currency symbol")
                .build());

        register(OptionDefinition.builder(GeneralSettingOptionKeys.CUSTOM_CURRENCY_EXCHANGE_RATE)
                .defaultValue(GeneralSettingOptionKeys.DEFAULT_CUSTOM_CURRENCY_EXCHANGE_RATE)
                .description("Custom currency units per USD")
                .build());
    }

    private void registerEpaySettings() {
        register(OptionDefinition.builder("PayAddress")
                .defaultValue("")
                .description("Epay gateway base URL; HTTP or HTTPS, without submit.php")
                .build());

        register(OptionDefinition.builder("CustomCallbackAddress")
                .defaultValue("")
                .description("Optional public callback base URL; ServerAddress is used when empty")
                .build());

        register(OptionDefinition.builder("EpayId")
                .defaultValue("")
                .description("Epay merchant identifier")
                .build());

        register(OptionDefinition.builder("EpayKey")
                .defaultValue("")
                .sensitive(true)
                .description("Epay merchant signing key")
                .build());

        register(OptionDefinition.builder("Price")
                .defaultValue("7.3")
                .description("Epay topup unit price in local currency")
                .build());

        register(OptionDefinition.builder("MinTopUp")
                .defaultValue("1")
                .description("Minimum Epay topup amount in base display currency")
                .build());

        register(OptionDefinition.builder("TopupGroupRatio")
                .defaultValue("{\"default\":1}")
                .description("JSON map of Epay topup group ratios")
                .build());

        register(OptionDefinition.builder("PayMethods")
                .defaultValue("[{\"name\":\"支付宝\",\"icon\":\"SiAlipay\",\"type\":\"alipay\"},"
                        + "{\"name\":\"微信\",\"icon\":\"SiWechat\",\"type\":\"wxpay\"}]")
                .description("JSON array of Epay payment methods exposed to wallet and subscription pages")
                .build());

        register(OptionDefinition.builder("payment_setting.amount_options")
                .defaultValue("[10,20,50,100,200,500]")
                .description("JSON array of preset Epay topup amounts")
                .build());

        register(OptionDefinition.builder("payment_setting.amount_discount")
                .defaultValue("{}")
                .description("JSON map of Epay topup amount discounts")
                .build());
    }

    private void register(OptionDefinition definition) {
        definitions.put(definition.getKey(), definition);
    }
}
