package com.tingyao.ai.newapi.domain.systemsetting.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.systemsetting.OptionUpdateResult;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

import static com.tingyao.ai.newapi.domain.option.constant.RatioOptionKeys.AUDIO_COMPLETION_RATIO;
import static com.tingyao.ai.newapi.domain.option.constant.RatioOptionKeys.AUDIO_RATIO;
import static com.tingyao.ai.newapi.domain.option.constant.RatioOptionKeys.CREATE_CACHE_RATIO;
import static com.tingyao.ai.newapi.domain.option.constant.RatioOptionKeys.GROUP_RATIO;
import static com.tingyao.ai.newapi.domain.option.constant.RatioOptionKeys.IMAGE_RATIO;

/** 对齐 Go 保存前的 map[string]float64 倍率配置校验。 */
@Component
public class RatioOptionUpdateValidator {

    private final ObjectMapper objectMapper;

    public RatioOptionUpdateValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Optional<OptionUpdateResult> validate(String key, String value) {
        String messageKey = resolveMessageKey(key);
        if (messageKey == null) {
            return Optional.empty();
        }

        try {
            JsonNode ratios = objectMapper.readTree(value);
            if (ratios == null || ratios.isNull()) {
                return Optional.empty();
            }
            if (!ratios.isObject() || hasInvalidValue(ratios)) {
                return Optional.of(OptionUpdateResult.rejectedKey(messageKey));
            }
            String negativeGroupName = GROUP_RATIO.equals(key) ? findNegativeGroupName(ratios) : null;
            if (negativeGroupName != null) {
                return Optional.of(OptionUpdateResult.rejectedKey(
                        I18nMessageKeys.OPTION_GROUP_RATIO_INVALID,
                        Map.of("Group", negativeGroupName)
                ));
            }
            return Optional.empty();
        } catch (Exception exception) {
            return Optional.of(OptionUpdateResult.rejectedKey(messageKey));
        }
    }

    private String resolveMessageKey(String key) {
        if (GROUP_RATIO.equals(key)) {
            return I18nMessageKeys.OPTION_GROUP_RATIO_INVALID;
        }
        if (IMAGE_RATIO.equals(key)) {
            return I18nMessageKeys.OPTION_IMAGE_RATIO_INVALID;
        }
        if (AUDIO_RATIO.equals(key)) {
            return I18nMessageKeys.OPTION_AUDIO_RATIO_INVALID;
        }
        if (AUDIO_COMPLETION_RATIO.equals(key)) {
            return I18nMessageKeys.OPTION_AUDIO_COMPLETION_RATIO_INVALID;
        }
        if (CREATE_CACHE_RATIO.equals(key)) {
            return I18nMessageKeys.OPTION_CREATE_CACHE_RATIO_INVALID;
        }
        return null;
    }

    private boolean hasInvalidValue(JsonNode ratios) {
        Iterator<Map.Entry<String, JsonNode>> fields = ratios.fields();
        while (fields.hasNext()) {
            JsonNode ratio = fields.next().getValue();
            if (ratio.isNull()) {
                continue;
            }
            if (!ratio.isNumber() || !Double.isFinite(ratio.asDouble())) {
                return true;
            }
        }
        return false;
    }

    private String findNegativeGroupName(JsonNode ratios) {
        Iterator<Map.Entry<String, JsonNode>> fields = ratios.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            JsonNode ratio = field.getValue();
            if (!ratio.isNull() && ratio.asDouble() < 0) {
                return field.getKey();
            }
        }
        return null;
    }
}
