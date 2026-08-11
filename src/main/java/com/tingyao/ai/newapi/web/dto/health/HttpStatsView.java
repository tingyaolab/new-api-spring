package com.tingyao.ai.newapi.web.dto.health;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Go middleware.GetStats 对应的 HTTP 统计响应。 */
public class HttpStatsView {

    /** 当前正在处理的连接数。 */
    @JsonProperty("active_connections")
    private final long activeConnections;

    public HttpStatsView(long activeConnections) {
        this.activeConnections = activeConnections;
    }

    public long getActiveConnections() {
        return activeConnections;
    }
}
