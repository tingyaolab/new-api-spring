package com.tingyao.ai.newapi.domain.channel.codex.model;

/** Codex 上游原始响应的状态和数据。 */
public class CodexWhamResponse {

    /** 上游 HTTP 状态码。 */
    private final int statusCode;

    /** 上游 JSON 或文本内容。 */
    private final Object data;

    public CodexWhamResponse(int statusCode, Object data) {
        this.statusCode = statusCode;
        this.data = data;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public Object getData() {
        return data;
    }
}
