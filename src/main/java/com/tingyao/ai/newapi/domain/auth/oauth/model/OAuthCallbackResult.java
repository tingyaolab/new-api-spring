package com.tingyao.ai.newapi.domain.auth.oauth.model;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class OAuthCallbackResult {

    private final boolean success;
    private final String messageKey;
    private final String directMessage;
    private final Map<String, Object> parameters;
    private final Object data;
    private final HttpStatus httpStatus;

    private OAuthCallbackResult(boolean success,
                                String messageKey,
                                String directMessage,
                                Map<String, Object> parameters,
                                Object data,
                                HttpStatus httpStatus) {
        this.success = success;
        this.messageKey = messageKey;
        this.directMessage = directMessage;
        this.parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
        this.data = data;
        this.httpStatus = httpStatus;
    }

    public static OAuthCallbackResult success(Object data) {
        return new OAuthCallbackResult(true, null, null, Map.of(), data, HttpStatus.OK);
    }

    public static OAuthCallbackResult bound() {
        return new OAuthCallbackResult(true, null, null, Map.of(), Map.of("action", "bind"), HttpStatus.OK);
    }

    public static OAuthCallbackResult failure(String messageKey, Map<String, Object> parameters, HttpStatus status) {
        return new OAuthCallbackResult(false, messageKey, null, parameters, null, status);
    }

    public static OAuthCallbackResult directFailure(String message) {
        return new OAuthCallbackResult(false, null, message, Map.of(), null, HttpStatus.OK);
    }

    public boolean isSuccess() {
        return success;
    }

    public boolean isBind() {
        return success && data instanceof Map<?, ?> map && "bind".equals(map.get("action"));
    }

    public String getMessageKey() {
        return messageKey;
    }

    public String getDirectMessage() {
        return directMessage;
    }

    public Map<String, Object> getParameters() {
        return parameters;
    }

    public Object getData() {
        return data;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
