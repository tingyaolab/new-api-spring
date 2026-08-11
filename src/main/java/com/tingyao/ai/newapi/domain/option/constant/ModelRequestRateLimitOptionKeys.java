package com.tingyao.ai.newapi.domain.option.constant;

/** 模型请求限流配置的 Option key。 */
public final class ModelRequestRateLimitOptionKeys {

    public static final String ENABLED = "ModelRequestRateLimitEnabled";
    public static final String DURATION_MINUTES = "ModelRequestRateLimitDurationMinutes";
    public static final String TOTAL_COUNT = "ModelRequestRateLimitCount";
    public static final String SUCCESS_COUNT = "ModelRequestRateLimitSuccessCount";
    public static final String GROUP = "ModelRequestRateLimitGroup";

    private ModelRequestRateLimitOptionKeys() {
    }
}
