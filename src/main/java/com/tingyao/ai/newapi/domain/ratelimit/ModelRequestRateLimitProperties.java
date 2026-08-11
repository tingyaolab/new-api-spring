package com.tingyao.ai.newapi.domain.ratelimit;

import java.util.Map;

public class ModelRequestRateLimitProperties {

    private final boolean enabled;
    private final int durationMinutes;
    private final int totalMaxCount;
    private final int successMaxCount;
    private final Map<String, ModelRequestRateLimitThreshold> groupThresholds;

    public ModelRequestRateLimitProperties(boolean enabled,
                                           int durationMinutes,
                                           int totalMaxCount,
                                           int successMaxCount,
                                           Map<String, ModelRequestRateLimitThreshold> groupThresholds) {
        this.enabled = enabled;
        this.durationMinutes = durationMinutes;
        this.totalMaxCount = totalMaxCount;
        this.successMaxCount = successMaxCount;
        this.groupThresholds = groupThresholds;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public int getTotalMaxCount() {
        return totalMaxCount;
    }

    public int getSuccessMaxCount() {
        return successMaxCount;
    }

    public Map<String, ModelRequestRateLimitThreshold> getGroupThresholds() {
        return groupThresholds;
    }
}
