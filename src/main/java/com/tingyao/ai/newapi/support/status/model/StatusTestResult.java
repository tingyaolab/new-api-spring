package com.tingyao.ai.newapi.support.status.model;

/** 管理员状态测试的领域结果。 */
public class StatusTestResult {

    /** 数据库是否可连接。 */
    private final boolean databaseAvailable;

    /** 当前活跃 HTTP 连接数。 */
    private final long activeConnections;

    public StatusTestResult(boolean databaseAvailable, long activeConnections) {
        this.databaseAvailable = databaseAvailable;
        this.activeConnections = activeConnections;
    }

    public boolean isDatabaseAvailable() {
        return databaseAvailable;
    }

    public long getActiveConnections() {
        return activeConnections;
    }
}
