package com.tingyao.ai.newapi.web.dto.systeminfo;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Go 兼容实例状态视图
 */
public class SystemInstanceView {

    @JsonProperty("node_name")
    private final String nodeName;
    private final String status;

    @JsonProperty("stale_after_seconds")
    private final long staleAfterSeconds;

    @JsonProperty("started_at")
    private final long startedAt;

    @JsonProperty("last_seen_at")
    private final long lastSeenAt;
    private final Object info;

    public SystemInstanceView(String nodeName,
                              String status,
                              long staleAfterSeconds,
                              long startedAt,
                              long lastSeenAt,
                              Object info) {
        this.nodeName = nodeName;
        this.status = status;
        this.staleAfterSeconds = staleAfterSeconds;
        this.startedAt = startedAt;
        this.lastSeenAt = lastSeenAt;
        this.info = info;
    }

    public String getNodeName() {
        return nodeName;
    }

    public String getStatus() {
        return status;
    }

    public long getStaleAfterSeconds() {
        return staleAfterSeconds;
    }

    public long getStartedAt() {
        return startedAt;
    }

    public long getLastSeenAt() {
        return lastSeenAt;
    }

    public Object getInfo() {
        return info;
    }
}
