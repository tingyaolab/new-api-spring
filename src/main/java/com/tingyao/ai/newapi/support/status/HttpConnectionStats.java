package com.tingyao.ai.newapi.support.status;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/** 保存当前进程内由 HTTP 统计过滤器覆盖的活跃连接数。 */
@Component
public class HttpConnectionStats {

    private final AtomicLong activeConnections = new AtomicLong();

    public void connectionOpened() {
        activeConnections.incrementAndGet();
    }

    public void connectionClosed() {
        activeConnections.decrementAndGet();
    }

    public long getActiveConnections() {
        return activeConnections.get();
    }
}
