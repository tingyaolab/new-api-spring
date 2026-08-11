package com.tingyao.ai.newapi.domain.ratelimit;

public class ModelRequestRateLimitThreshold {

    private final int totalMaxCount;
    private final int successMaxCount;

    public ModelRequestRateLimitThreshold(int totalMaxCount, int successMaxCount) {
        this.totalMaxCount = totalMaxCount;
        this.successMaxCount = successMaxCount;
    }

    public int getTotalMaxCount() {
        return totalMaxCount;
    }

    public int getSuccessMaxCount() {
        return successMaxCount;
    }
}
