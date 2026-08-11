package com.tingyao.ai.newapi.domain.systemsetting.validation;

import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import org.springframework.stereotype.Component;

/** 校验 Go theme.frontend 配置的可选值。 */
@Component
public class ThemeOptionUpdateValidator {

    public boolean supports(String key) {
        return ThemeOptionKeys.FRONTEND.equals(key);
    }

    public boolean isValid(String value) {
        return ThemeOptionKeys.isSupportedTheme(value);
    }
}
