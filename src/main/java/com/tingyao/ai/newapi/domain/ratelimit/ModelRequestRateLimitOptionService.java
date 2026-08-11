package com.tingyao.ai.newapi.domain.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.ModelRequestRateLimitOptionKeys;
import com.tingyao.ai.newapi.domain.ratelimit.exception.ModelRequestRateLimitGroupParseException;
import com.tingyao.ai.newapi.domain.ratelimit.parser.ModelRequestRateLimitGroupParser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class ModelRequestRateLimitOptionService {

    private final OptionService optionService;
    private final ModelRequestRateLimitGroupParser groupParser;

    public ModelRequestRateLimitOptionService(OptionService optionService, ObjectMapper objectMapper) {
        this(optionService, new ModelRequestRateLimitGroupParser(objectMapper));
    }

    @Autowired
    public ModelRequestRateLimitOptionService(OptionService optionService,
                                              ModelRequestRateLimitGroupParser groupParser) {
        this.optionService = optionService;
        this.groupParser = groupParser;
    }

    public ModelRequestRateLimitProperties loadProperties() {
        return new ModelRequestRateLimitProperties(
                readBoolean(ModelRequestRateLimitOptionKeys.ENABLED, false),
                readPositiveInt(ModelRequestRateLimitOptionKeys.DURATION_MINUTES, 1),
                readNonNegativeInt(ModelRequestRateLimitOptionKeys.TOTAL_COUNT, 0),
                readPositiveInt(ModelRequestRateLimitOptionKeys.SUCCESS_COUNT, 1000),
                readGroupThresholds()
        );
    }

    private boolean readBoolean(String key, boolean defaultValue) {
        return optionService.getValue(key)
                .map(Boolean::parseBoolean)
                .orElse(defaultValue);
    }

    private int readNonNegativeInt(String key, int defaultValue) {
        int value = readInt(key, defaultValue);
        if (value < 0) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, key + " must be greater than or equal to 0");
        }
        return value;
    }

    private int readPositiveInt(String key, int defaultValue) {
        int value = readInt(key, defaultValue);
        if (value < 1) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, key + " must be greater than or equal to 1");
        }
        return value;
    }

    private int readInt(String key, int defaultValue) {
        String rawValue = optionService.getValue(key).orElse(String.valueOf(defaultValue));
        try {
            return Integer.parseInt(rawValue.trim());
        } catch (NumberFormatException exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, key + " must be an integer");
        }
    }

    private Map<String, ModelRequestRateLimitThreshold> readGroupThresholds() {
        String rawValue = optionService.getValue(ModelRequestRateLimitOptionKeys.GROUP).orElse("{}");
        try {
            return groupParser.parse(rawValue);
        } catch (ModelRequestRateLimitGroupParseException exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Model request rate limit group is invalid");
        }
    }
}
