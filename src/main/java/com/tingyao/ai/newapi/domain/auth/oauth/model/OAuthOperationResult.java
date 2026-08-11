package com.tingyao.ai.newapi.domain.auth.oauth.model;

/** 承载 OAuth 业务成功状态和待翻译消息 key。 */
public class OAuthOperationResult {

    private final boolean success;
    private final String messageKey;

    private OAuthOperationResult(boolean success, String messageKey) {
        this.success = success;
        this.messageKey = messageKey;
    }

    public static OAuthOperationResult success() {
        return new OAuthOperationResult(true, "");
    }

    public static OAuthOperationResult failure(String messageKey) {
        return new OAuthOperationResult(false, messageKey);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessageKey() {
        return messageKey;
    }
}
