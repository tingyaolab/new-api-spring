package com.tingyao.ai.newapi.domain.security.verification;

import com.tingyao.ai.newapi.web.dto.security.SecureVerificationView;

/** 安全验证的业务结果，避免控制器承载验证分支。 */
public class SecureVerificationResult {

    private final boolean success;
    private final String message;
    private final SecureVerificationView view;

    private SecureVerificationResult(boolean success, String message, SecureVerificationView view) {
        this.success = success;
        this.message = message;
        this.view = view;
    }

    public static SecureVerificationResult success(SecureVerificationView view) {
        return new SecureVerificationResult(true, "验证成功", view);
    }

    public static SecureVerificationResult failure(String message) {
        return new SecureVerificationResult(false, message, null);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public SecureVerificationView getView() {
        return view;
    }
}
