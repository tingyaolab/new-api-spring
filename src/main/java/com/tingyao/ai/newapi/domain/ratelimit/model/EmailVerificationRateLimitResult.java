package com.tingyao.ai.newapi.domain.ratelimit.model;

/** 邮箱验证码限流检查结果。 */
public class EmailVerificationRateLimitResult {

    /** 是否允许本次发送。 */
    private final boolean allowed;

    /** Redis 场景下的建议等待秒数。 */
    private final long waitSeconds;

    private EmailVerificationRateLimitResult(boolean allowed, long waitSeconds) {
        this.allowed = allowed;
        this.waitSeconds = waitSeconds;
    }

    public static EmailVerificationRateLimitResult allowed() {
        return new EmailVerificationRateLimitResult(true, 0L);
    }

    public static EmailVerificationRateLimitResult rejected(long waitSeconds) {
        return new EmailVerificationRateLimitResult(false, waitSeconds);
    }

    public boolean isAllowed() {
        return allowed;
    }

    public long getWaitSeconds() {
        return waitSeconds;
    }
}
