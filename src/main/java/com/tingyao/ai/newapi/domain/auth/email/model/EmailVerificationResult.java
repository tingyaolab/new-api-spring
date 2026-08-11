package com.tingyao.ai.newapi.domain.auth.email.model;

/** 邮箱验证码发送结果，保留 Go 的 HTTP 200 业务失败语义。 */
public class EmailVerificationResult {

    /** 是否发送成功。 */
    private final boolean success;

    /** 前端可展示的结果说明。 */
    private final String message;

    private EmailVerificationResult(boolean success, String message) {
        this.success = success;
        this.message = message;
    }

    public static EmailVerificationResult success() {
        return new EmailVerificationResult(true, "");
    }

    public static EmailVerificationResult failure(String message) {
        return new EmailVerificationResult(false, message);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }
}
