package com.tingyao.ai.newapi.domain.uptime.model;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Uptime Kuma 监控项公开结果。 */
public class UptimeMonitor {

    /** 监控项名称。 */
    private final String name;

    /** 24 小时在线率，范围通常为 0～1。 */
    private final double uptime;

    /** Uptime Kuma 当前状态值。 */
    private final int status;

    /** Uptime Kuma 子分组名称。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private final String group;

    public UptimeMonitor(String name, double uptime, int status, String group) {
        this.name = name;
        this.uptime = uptime;
        this.status = status;
        this.group = group;
    }

    public String getName() {
        return name;
    }

    public double getUptime() {
        return uptime;
    }

    public int getStatus() {
        return status;
    }

    public String getGroup() {
        return group;
    }
}
