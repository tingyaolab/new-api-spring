package com.tingyao.ai.newapi.common.error;

/**
 * 上游渠道调用异常
 * 对齐 Go types.NewAPIError（StatusCode/errorCode/skipRetry）
 * 与 BusinessException 分离，避免业务错误与上游 HTTP 错误语义混杂
 */
public class ChannelUpstreamException extends RuntimeException {

    /** 上游响应 HTTP 状态码，未知时为 null */
    private final Integer upstreamStatusCode;

    /** 上游错误类型/errorCode，例如 "channel:invalid_key" */
    private final String upstreamErrorType;

    /** 是否跳过重试，对齐 Go skipRetry 语义 */
    private final boolean skipRetry;

    public ChannelUpstreamException(Integer upstreamStatusCode,
                                    String upstreamErrorType,
                                    boolean skipRetry,
                                    String message) {
        super(message);
        this.upstreamStatusCode = upstreamStatusCode;
        this.upstreamErrorType = upstreamErrorType;
        this.skipRetry = skipRetry;
    }

    public ChannelUpstreamException(Integer upstreamStatusCode,
                                    String upstreamErrorType,
                                    boolean skipRetry,
                                    String message,
                                    Throwable cause) {
        super(message, cause);
        this.upstreamStatusCode = upstreamStatusCode;
        this.upstreamErrorType = upstreamErrorType;
        this.skipRetry = skipRetry;
    }

    public Integer getUpstreamStatusCode() {
        return upstreamStatusCode;
    }

    public String getUpstreamErrorType() {
        return upstreamErrorType;
    }

    public boolean isSkipRetry() {
        return skipRetry;
    }
}
