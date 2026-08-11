package com.tingyao.ai.newapi.domain.channel.test;

/**
 * 单次通道测试的原始上游结果
 * upstream(statusCode, body, elapsedMs) 表示上游有 HTTP 响应
 * localError(reason, elapsedMs) 表示上游不可达 / 客户端异常
 */
public final class ChannelTestClientResult {

    private final boolean localError;
    private final int statusCode;
    private final String body;
    private final long elapsedMillis;
    private final String localErrorMessage;
    private final String usingKey;

    private ChannelTestClientResult(boolean localError,
                                    int statusCode,
                                    String body,
                                    long elapsedMillis,
                                    String localErrorMessage, String usingKey) {
        this.localError = localError;
        this.statusCode = statusCode;
        this.body = body;
        this.elapsedMillis = elapsedMillis;
        this.localErrorMessage = localErrorMessage;
        this.usingKey = usingKey;
    }

    public static ChannelTestClientResult upstream(int statusCode, String body, long elapsedMillis) {
        return new ChannelTestClientResult(false, statusCode, body, elapsedMillis, null, null);
    }

    public static ChannelTestClientResult localError(String reason, long elapsedMillis) {
        return new ChannelTestClientResult(true, 0, null, elapsedMillis, reason, null);
    }

    public ChannelTestClientResult withUsingKey(String key) {
        return new ChannelTestClientResult(localError, statusCode, body, elapsedMillis, localErrorMessage, key);
    }

    public boolean isLocalError() {
        return localError;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getBody() {
        return body;
    }

    public long getElapsedMillis() {
        return elapsedMillis;
    }

    public String getLocalErrorMessage() {
        return localErrorMessage;
    }
    public String getUsingKey() { return usingKey; }
}
