package com.tingyao.ai.newapi.domain.auth.oauth.provider;

import java.util.Map;

public class OAuthProviderException extends RuntimeException {

    private final String messageKey;
    private final Map<String, Object> parameters;

    public OAuthProviderException(String messageKey, Map<String, Object> parameters) {
        super(messageKey);
        this.messageKey = messageKey;
        this.parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
    }

    public OAuthProviderException(String messageKey, Map<String, Object> parameters, Throwable cause) {
        super(messageKey, cause);
        this.messageKey = messageKey;
        this.parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
    }

    public String getMessageKey() {
        return messageKey;
    }

    public Map<String, Object> getParameters() {
        return parameters;
    }
}
