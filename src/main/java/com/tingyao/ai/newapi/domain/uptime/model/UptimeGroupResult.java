package com.tingyao.ai.newapi.domain.uptime.model;

import java.util.List;

/** Uptime Kuma 分类聚合结果。 */
public class UptimeGroupResult {

    /** 管理员配置的分类名称。 */
    private final String categoryName;

    /** 分类下的监控项。 */
    private final List<UptimeMonitor> monitors;

    public UptimeGroupResult(String categoryName, List<UptimeMonitor> monitors) {
        this.categoryName = categoryName;
        this.monitors = List.copyOf(monitors);
    }

    public static UptimeGroupResult empty(String categoryName) {
        return new UptimeGroupResult(categoryName, List.of());
    }

    public String getCategoryName() {
        return categoryName;
    }

    public List<UptimeMonitor> getMonitors() {
        return monitors;
    }
}
