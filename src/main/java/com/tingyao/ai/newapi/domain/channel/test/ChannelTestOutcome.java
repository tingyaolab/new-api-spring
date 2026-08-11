package com.tingyao.ai.newapi.domain.channel.test;

/**
 * 通道测试对外结果视图
 * - success:  测试是否成功（HTTP 200 且响应体无 error）
 * - message:  失败信息，成功时为空
 * - timeMs:   端到端耗时（毫秒）
 * - errorCode: 与 Go 端 error_code 对齐，本期仅在响应体解析出上游 error 时填充
 */
public final class ChannelTestOutcome {

    private final boolean success;
    private final String message;
    private final long timeMs;
    private final String errorCode;
    private final boolean localError;
    private final Integer upstreamStatusCode;
    private final String upstreamBody;
    private final String usingKey;

    private ChannelTestOutcome(boolean success,
                               String message,
                               long timeMs,
                               String errorCode,
                               boolean localError,
                               Integer upstreamStatusCode,
                               String upstreamBody,
                               String usingKey) {
        this.success = success;
        this.message = message;
        this.timeMs = timeMs;
        this.errorCode = errorCode;
        this.localError = localError;
        this.upstreamStatusCode = upstreamStatusCode;
        this.upstreamBody = upstreamBody;
        this.usingKey = usingKey;
    }

    public static ChannelTestOutcome success(long timeMs) {
        return new ChannelTestOutcome(true, "", timeMs, null, false, null, null, null);
    }

    public static ChannelTestOutcome failure(String message, long timeMs, String errorCode) {
        return new ChannelTestOutcome(false, message == null ? "" : message, timeMs, errorCode,
                false, null, null, null);
    }

    public static ChannelTestOutcome localFailure(String message, long timeMs, String usingKey) {
        return new ChannelTestOutcome(false, message == null ? "" : message, timeMs, null,
                true, null, null, usingKey);
    }

    public static ChannelTestOutcome upstreamFailure(String message,
                                                     long timeMs,
                                                     String errorCode,
                                                     int upstreamStatusCode,
                                                     String upstreamBody,
                                                     String usingKey) {
        return new ChannelTestOutcome(false, message == null ? "" : message, timeMs, errorCode,
                false, upstreamStatusCode, upstreamBody, usingKey);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public long getTimeMs() {
        return timeMs;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public boolean isLocalError() {
        return localError;
    }

    public Integer getUpstreamStatusCode() {
        return upstreamStatusCode;
    }

    public String getUpstreamBody() {
        return upstreamBody;
    }

    public String getUsingKey() {
        return usingKey;
    }
}
