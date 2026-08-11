package com.tingyao.ai.newapi.domain.auth.passwordreset.model;

/** 密码重置业务结果，失败时携带 i18n key。 */
public class PasswordResetResult {

    private final boolean success;
    private final String messageKey;
    private final String password;

    private PasswordResetResult(boolean success, String messageKey, String password) {
        this.success = success;
        this.messageKey = messageKey;
        this.password = password;
    }

    public static PasswordResetResult success() {
        return new PasswordResetResult(true, "", null);
    }

    public static PasswordResetResult success(String password) {
        return new PasswordResetResult(true, "", password);
    }

    public static PasswordResetResult failure(String messageKey) {
        return new PasswordResetResult(false, messageKey, null);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public String getPassword() {
        return password;
    }
}
