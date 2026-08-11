package com.tingyao.ai.newapi.domain.systemsetting.validation;

import com.tingyao.ai.newapi.domain.console.validation.ConsoleSettingsContentValidator;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import com.tingyao.ai.newapi.domain.systemsetting.OptionUpdateResult;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** 保存 Console JSON 配置前复用 Go 兼容内容校验器。 */
@Component
public class ConsoleSettingsOptionUpdateValidator {

    private final ConsoleSettingsContentValidator contentValidator;

    public ConsoleSettingsOptionUpdateValidator(ConsoleSettingsContentValidator contentValidator) {
        this.contentValidator = contentValidator;
    }

    public Optional<OptionUpdateResult> validate(String key, String value) {
        if (!isConsoleContentKey(key)) {
            return Optional.empty();
        }
        if (contentValidator.isValid(key, value)) {
            return Optional.empty();
        }
        return Optional.of(OptionUpdateResult.rejectedKey(I18nMessageKeys.OPTION_CONSOLE_SETTINGS_INVALID));
    }

    private boolean isConsoleContentKey(String key) {
        return ConsoleOptionKeys.API_INFO.equals(key)
                || ConsoleOptionKeys.ANNOUNCEMENTS.equals(key)
                || ConsoleOptionKeys.FAQ.equals(key)
                || ConsoleOptionKeys.UPTIME_KUMA_GROUPS.equals(key);
    }
}
