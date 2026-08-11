package com.tingyao.ai.newapi.domain.security.turnstile;

/** Turnstile 校验结果，只向 Web 层提供安全的失败消息。 */
public class TurnstileVerificationResult {

    private final boolean success;
    private final String message;

    private TurnstileVerificationResult(boolean success, String message) {
        this.success = success;
        this.message = message;
    }

    public static TurnstileVerificationResult success() {
        return new TurnstileVerificationResult(true, "");
    }

    public static TurnstileVerificationResult failure(String message) {
        return new TurnstileVerificationResult(false, message);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }
}
