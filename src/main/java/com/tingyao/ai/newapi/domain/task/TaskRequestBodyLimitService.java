package com.tingyao.ai.newapi.domain.task;

import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Service;

@Service
public class TaskRequestBodyLimitService {

    private static final String OPTION_MAX_REQUEST_BODY_MB = "MaxRequestBodyMB";
    private static final long DEFAULT_MAX_REQUEST_BODY_MB = 128L;

    private final OptionService optionService;

    public TaskRequestBodyLimitService(OptionService optionService) {
        this.optionService = optionService;
    }

    public long resolveMaxRequestBodyBytes() {
        long maxRequestBodyMb = optionService.getValue(OPTION_MAX_REQUEST_BODY_MB)
                .map(this::parseLong)
                .filter(value -> value > 0)
                .orElse(DEFAULT_MAX_REQUEST_BODY_MB);
        return maxRequestBodyMb * 1024 * 1024;
    }

    private long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return DEFAULT_MAX_REQUEST_BODY_MB;
        }
    }
}
