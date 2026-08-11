package com.tingyao.ai.newapi.domain.auth.oauth;

public class OAuthUserCreationException extends RuntimeException {

    private final String messageKey;

    public OAuthUserCreationException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String getMessageKey() {
        return messageKey;
    }
}
