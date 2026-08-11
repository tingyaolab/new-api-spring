package com.tingyao.ai.newapi.domain.ratelimit;

public class RouteRateLimitRule {
    private final boolean enabled;
    private final int maxRequests;
    private final int durationSeconds;

    public RouteRateLimitRule(boolean enabled, int maxRequests, int durationSeconds) {
        this.enabled = enabled;
        this.maxRequests = maxRequests;
        this.durationSeconds = durationSeconds;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getMaxRequests() {
        return maxRequests;
    }

    public int getDurationSeconds() {
        return durationSeconds;
    }

    public boolean isLimited() {
        return enabled && maxRequests > 0 && durationSeconds > 0;
    }
}
