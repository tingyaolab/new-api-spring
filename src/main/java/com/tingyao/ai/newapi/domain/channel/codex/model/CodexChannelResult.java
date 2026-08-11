package com.tingyao.ai.newapi.domain.channel.codex.model;

/** Codex 管理接口返回给控制器的裸响应数据。 */
public class CodexChannelResult {

    /** 是否成功。 */
    private final boolean success;

    /** 失败时的国际化消息 key。 */
    private final String messageKey;

    /** 上游 HTTP 状态码。 */
    private final Integer upstreamStatus;

    /** 前端需要原样读取的上游数据。 */
    private final Object data;

    private CodexChannelResult(boolean success, String messageKey, Integer upstreamStatus, Object data) {
        this.success = success;
        this.messageKey = messageKey;
        this.upstreamStatus = upstreamStatus;
        this.data = data;
    }

    public static CodexChannelResult success(Object data) {
        return new CodexChannelResult(true, "", null, data);
    }

    public static CodexChannelResult upstream(int upstreamStatus, Object data) {
        return new CodexChannelResult(upstreamStatus >= 200 && upstreamStatus < 300, "", upstreamStatus, data);
    }

    public static CodexChannelResult failure(String messageKey) {
        return new CodexChannelResult(false, messageKey, null, null);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public Integer getUpstreamStatus() {
        return upstreamStatus;
    }

    public Object getData() {
        return data;
    }
}
