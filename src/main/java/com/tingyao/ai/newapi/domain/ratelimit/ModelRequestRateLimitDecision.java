package com.tingyao.ai.newapi.domain.ratelimit;

public class ModelRequestRateLimitDecision {

    private final boolean allowed;
    private final String message;

    private ModelRequestRateLimitDecision(boolean allowed, String message) {
        this.allowed = allowed;
        this.message = message;
    }

    public static ModelRequestRateLimitDecision allowed() {
        return new ModelRequestRateLimitDecision(true, null);
    }

    public static ModelRequestRateLimitDecision rejected(String message) {
        return new ModelRequestRateLimitDecision(false, message);
    }

    public boolean isAllowed() {
        return allowed;
    }

    public String getMessage() {
        return message;
    }
}
