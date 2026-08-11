package com.tingyao.ai.newapi.common.error;

public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Integer responseStatusCode;
    private final boolean skipRetry;

    public BusinessException(ErrorCode errorCode, String message) {
        this(errorCode, message, null);
    }

    public BusinessException(ErrorCode errorCode, String message, Integer responseStatusCode) {
        this(errorCode, message, responseStatusCode, false);
    }

    public BusinessException(ErrorCode errorCode, String message, Integer responseStatusCode, boolean skipRetry) {
        super(message);
        this.errorCode = errorCode;
        this.responseStatusCode = responseStatusCode;
        this.skipRetry = skipRetry;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public int getResponseStatusCode() {
        return responseStatusCode == null ? errorCode.getHttpStatus().value() : responseStatusCode;
    }

    public boolean isSkipRetry() {
        return skipRetry;
    }
}
