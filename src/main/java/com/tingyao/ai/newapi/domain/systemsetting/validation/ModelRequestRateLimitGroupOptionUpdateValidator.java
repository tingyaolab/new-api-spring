package com.tingyao.ai.newapi.domain.systemsetting.validation;

import com.tingyao.ai.newapi.domain.option.constant.ModelRequestRateLimitOptionKeys;
import com.tingyao.ai.newapi.domain.ratelimit.enums.ModelRequestRateLimitGroupErrorType;
import com.tingyao.ai.newapi.domain.ratelimit.exception.ModelRequestRateLimitGroupParseException;
import com.tingyao.ai.newapi.domain.ratelimit.parser.ModelRequestRateLimitGroupParser;
import com.tingyao.ai.newapi.domain.systemsetting.OptionUpdateResult;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/** 保存模型请求分组限流配置前复用 Go 兼容解析器校验。 */
@Component
public class ModelRequestRateLimitGroupOptionUpdateValidator {

    private final ModelRequestRateLimitGroupParser groupParser;

    public ModelRequestRateLimitGroupOptionUpdateValidator(ModelRequestRateLimitGroupParser groupParser) {
        this.groupParser = groupParser;
    }

    public Optional<OptionUpdateResult> validate(String key, String value) {
        if (!ModelRequestRateLimitOptionKeys.GROUP.equals(key)) {
            return Optional.empty();
        }
        try {
            groupParser.parse(value);
            return Optional.empty();
        } catch (ModelRequestRateLimitGroupParseException exception) {
            return Optional.of(toRejectedResult(exception));
        }
    }

    private OptionUpdateResult toRejectedResult(ModelRequestRateLimitGroupParseException exception) {
        if (exception.getErrorType() == ModelRequestRateLimitGroupErrorType.INVALID_LIMIT) {
            return OptionUpdateResult.rejectedKey(
                    I18nMessageKeys.OPTION_MODEL_REQUEST_RATE_LIMIT_GROUP_INVALID_LIMIT,
                    buildParameters(exception)
            );
        }
        if (exception.getErrorType() == ModelRequestRateLimitGroupErrorType.LIMIT_EXCEEDS_MAX) {
            return OptionUpdateResult.rejectedKey(
                    I18nMessageKeys.OPTION_MODEL_REQUEST_RATE_LIMIT_GROUP_LIMIT_EXCEEDS_MAX,
                    buildParameters(exception)
            );
        }
        return OptionUpdateResult.rejectedKey(I18nMessageKeys.OPTION_MODEL_REQUEST_RATE_LIMIT_GROUP_INVALID);
    }

    private Map<String, Object> buildParameters(ModelRequestRateLimitGroupParseException exception) {
        return Map.of(
                "Group", exception.getGroup(),
                "Total", exception.getTotalCount(),
                "Success", exception.getSuccessCount()
        );
    }
}
