package com.tingyao.ai.newapi.web.dto.health;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** 管理员状态测试的顶层响应，不使用通用 data 包装。 */
public class StatusTestResponse {

    /** 数据库探活是否成功。 */
    private final boolean success;

    /** 已按请求语言翻译的状态说明。 */
    private final String message;

    /** 探活成功时返回的 HTTP 统计。 */
    @JsonProperty("http_stats")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final HttpStatsView httpStats;

    public StatusTestResponse(boolean success, String message, HttpStatsView httpStats) {
        this.success = success;
        this.message = message;
        this.httpStats = httpStats;
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public HttpStatsView getHttpStats() {
        return httpStats;
    }
}
