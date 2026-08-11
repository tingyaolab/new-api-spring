package com.tingyao.ai.newapi.domain.security.passkey.model;

/** 供前端按 Go success/message 语义处理的 Passkey 业务结果。 */
public class PasskeyOperationResult<T> {

    private final boolean success;
    private final String message;
    private final T data;

    private PasskeyOperationResult(boolean success, String message, T data) {
        this.success = success;
        this.message = message;
        this.data = data;
    }

    public static <T> PasskeyOperationResult<T> success(T data) {
        return new PasskeyOperationResult<>(true, "", data);
    }

    public static <T> PasskeyOperationResult<T> success(String message, T data) {
        return new PasskeyOperationResult<>(true, message, data);
    }

    public static <T> PasskeyOperationResult<T> failure(String message) {
        return new PasskeyOperationResult<>(false, message, null);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }
}
