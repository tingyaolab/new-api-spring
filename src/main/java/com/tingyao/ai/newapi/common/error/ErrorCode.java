package com.tingyao.ai.newapi.common.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    INVALID_ARGUMENT("INVALID_ARGUMENT", HttpStatus.BAD_REQUEST),
    PAYLOAD_TOO_LARGE("PAYLOAD_TOO_LARGE", HttpStatus.PAYLOAD_TOO_LARGE),
    BAD_GATEWAY("BAD_GATEWAY", HttpStatus.BAD_GATEWAY),
    NOT_FOUND("NOT_FOUND", HttpStatus.NOT_FOUND),
    NOT_IMPLEMENTED("NOT_IMPLEMENTED", HttpStatus.NOT_IMPLEMENTED),
    UNAUTHORIZED("UNAUTHORIZED", HttpStatus.UNAUTHORIZED),
    FORBIDDEN("FORBIDDEN", HttpStatus.FORBIDDEN),
    BUSINESS_ERROR("BUSINESS_ERROR", HttpStatus.BAD_REQUEST),
    SYSTEM_ERROR("SYSTEM_ERROR", HttpStatus.INTERNAL_SERVER_ERROR),
    STARTUP_ERROR("STARTUP_ERROR", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String code;
    private final HttpStatus httpStatus;

    ErrorCode(String code, HttpStatus httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
