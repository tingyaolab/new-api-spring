package com.tingyao.ai.newapi.domain.option.constant;

/** 认证设置页与 Go Option 更新接口共用的配置 key。 */
public final class AuthenticationOptionKeys {

    public static final String GITHUB_OAUTH_ENABLED = "GitHubOAuthEnabled";
    public static final String GITHUB_CLIENT_ID = "GitHubClientId";
    public static final String LINUX_DO_OAUTH_ENABLED = "LinuxDOOAuthEnabled";
    public static final String LINUX_DO_CLIENT_ID = "LinuxDOClientId";
    public static final String WECHAT_AUTH_ENABLED = "WeChatAuthEnabled";
    public static final String WECHAT_SERVER_ADDRESS = "WeChatServerAddress";
    public static final String TELEGRAM_OAUTH_ENABLED = "TelegramOAuthEnabled";
    public static final String TELEGRAM_BOT_TOKEN = "TelegramBotToken";
    public static final String TURNSTILE_CHECK_ENABLED = "TurnstileCheckEnabled";
    public static final String TURNSTILE_SITE_KEY = "TurnstileSiteKey";
    public static final String EMAIL_DOMAIN_RESTRICTION_ENABLED = "EmailDomainRestrictionEnabled";
    public static final String EMAIL_DOMAIN_WHITELIST = "EmailDomainWhitelist";
    public static final String DISCORD_ENABLED = "discord.enabled";
    public static final String DISCORD_CLIENT_ID = "discord.client_id";
    public static final String DISCORD_CLIENT_SECRET = "discord.client_secret";
    public static final String OIDC_ENABLED = "oidc.enabled";
    public static final String OIDC_CLIENT_ID = "oidc.client_id";
    public static final String OIDC_CLIENT_SECRET = "oidc.client_secret";
    public static final String OIDC_WELL_KNOWN = "oidc.well_known";
    public static final String OIDC_AUTHORIZATION_ENDPOINT = "oidc.authorization_endpoint";
    public static final String OIDC_TOKEN_ENDPOINT = "oidc.token_endpoint";
    public static final String OIDC_USER_INFO_ENDPOINT = "oidc.user_info_endpoint";

    private AuthenticationOptionKeys() {
    }
}
