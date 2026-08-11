package com.tingyao.ai.newapi.domain.systemsetting.validation;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.systemsetting.OptionUpdateResult;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Component;

import java.util.Optional;

import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.DISCORD_CLIENT_ID;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.DISCORD_ENABLED;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.EMAIL_DOMAIN_RESTRICTION_ENABLED;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.EMAIL_DOMAIN_WHITELIST;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.GITHUB_CLIENT_ID;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.GITHUB_OAUTH_ENABLED;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.LINUX_DO_CLIENT_ID;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.LINUX_DO_OAUTH_ENABLED;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.OIDC_CLIENT_ID;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.OIDC_ENABLED;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.TELEGRAM_BOT_TOKEN;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.TELEGRAM_OAUTH_ENABLED;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.TURNSTILE_CHECK_ENABLED;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.TURNSTILE_SITE_KEY;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.WECHAT_AUTH_ENABLED;
import static com.tingyao.ai.newapi.domain.option.constant.AuthenticationOptionKeys.WECHAT_SERVER_ADDRESS;

/** 保存登录开关前，复现 Go 对所需配置是否为空的检查。 */
@Component
public class AuthenticationOptionUpdateValidator {

    private final OptionService optionService;

    public AuthenticationOptionUpdateValidator(OptionService optionService) {
        this.optionService = optionService;
    }

    public Optional<OptionUpdateResult> validate(String key, String value) {
        if (!"true".equals(value)) {
            return Optional.empty();
        }
        if (GITHUB_OAUTH_ENABLED.equals(key)) {
            return rejectWhenMissing(GITHUB_CLIENT_ID, I18nMessageKeys.OPTION_GITHUB_CONFIG_REQUIRED);
        }
        if (DISCORD_ENABLED.equals(key)) {
            return rejectWhenMissing(DISCORD_CLIENT_ID, I18nMessageKeys.OPTION_DISCORD_CONFIG_REQUIRED);
        }
        if (OIDC_ENABLED.equals(key)) {
            return rejectWhenMissing(OIDC_CLIENT_ID, I18nMessageKeys.OPTION_OIDC_CONFIG_REQUIRED);
        }
        if (LINUX_DO_OAUTH_ENABLED.equals(key)) {
            return rejectWhenMissing(LINUX_DO_CLIENT_ID, I18nMessageKeys.OPTION_LINUXDO_CONFIG_REQUIRED);
        }
        if (EMAIL_DOMAIN_RESTRICTION_ENABLED.equals(key)) {
            return rejectWhenMissing(EMAIL_DOMAIN_WHITELIST, I18nMessageKeys.OPTION_EMAIL_DOMAIN_WHITELIST_REQUIRED);
        }
        if (WECHAT_AUTH_ENABLED.equals(key)) {
            return rejectWhenMissing(WECHAT_SERVER_ADDRESS, I18nMessageKeys.OPTION_WECHAT_CONFIG_REQUIRED);
        }
        if (TURNSTILE_CHECK_ENABLED.equals(key)) {
            return rejectWhenMissing(TURNSTILE_SITE_KEY, I18nMessageKeys.OPTION_TURNSTILE_CONFIG_REQUIRED);
        }
        if (TELEGRAM_OAUTH_ENABLED.equals(key)) {
            return rejectWhenMissing(TELEGRAM_BOT_TOKEN, I18nMessageKeys.OPTION_TELEGRAM_CONFIG_REQUIRED);
        }
        return Optional.empty();
    }

    private Optional<OptionUpdateResult> rejectWhenMissing(String requiredOptionKey, String messageKey) {
        if (optionService.getValue(requiredOptionKey).map(String::isEmpty).orElse(true)) {
            return Optional.of(OptionUpdateResult.rejectedKey(messageKey));
        }
        return Optional.empty();
    }
}
