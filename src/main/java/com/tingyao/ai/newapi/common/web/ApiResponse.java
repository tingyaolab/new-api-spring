package com.tingyao.ai.newapi.common.web;

public class ApiResponse<T> {

    private final boolean success;
    private final String message;
    private final T data;
    private final String requestId;

    private ApiResponse(boolean success, String message, T data, String requestId) {
        this.success = success;
        this.message = message;
        this.data = data;
        this.requestId = requestId;
    }

    public static <T> ApiResponse<T> success(T data, String requestId) {
        return new ApiResponse<>(true, "", data, requestId);
    }

    public static <T> ApiResponse<T> success(String message, T data, String requestId) {
        return new ApiResponse<>(true, message, data, requestId);
    }

    public static ApiResponse<Void> success(String requestId) {
        return new ApiResponse<>(true, "", null, requestId);
    }

    public static ApiResponse<Void> failure(String message, String requestId) {
        return new ApiResponse<>(false, message, null, requestId);
    }

    public static <T> ApiResponse<T> failure(String message, T data, String requestId) {
        return new ApiResponse<>(false, message, data, requestId);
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

    public String getRequestId() {
        return requestId;
    }

    public static <T> ApiResponse<T> ok(T data, String requestId) {
        return new ApiResponse<>(true, "success", data, requestId);
    }

}
