package com.tingyao.ai.newapi.domain.systemsetting.validation;

import com.tingyao.ai.newapi.domain.channel.disable.StatusCodeRangeParseException;
import com.tingyao.ai.newapi.domain.channel.disable.StatusCodeRangeParser;
import com.tingyao.ai.newapi.domain.option.constant.StatusCodeRangeOptionKeys;
import com.tingyao.ai.newapi.domain.systemsetting.OptionUpdateResult;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/** 保存自动禁用和自动重试状态码规则前的 Go 兼容校验。 */
@Component
public class StatusCodeRangeOptionUpdateValidator {

    public Optional<OptionUpdateResult> validate(String key, String value) {
        if (!supports(key)) {
            return Optional.empty();
        }
        try {
            StatusCodeRangeParser.parse(value);
            return Optional.empty();
        } catch (StatusCodeRangeParseException exception) {
            return Optional.of(OptionUpdateResult.rejectedKey(
                    I18nMessageKeys.OPTION_HTTP_STATUS_CODE_RULES_INVALID,
                    Map.of("Rules", String.join(", ", exception.getInvalidTokens()))
            ));
        }
    }

    private boolean supports(String key) {
        return StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES.equals(key)
                || StatusCodeRangeOptionKeys.AUTOMATIC_RETRY_STATUS_CODES.equals(key);
    }
}
