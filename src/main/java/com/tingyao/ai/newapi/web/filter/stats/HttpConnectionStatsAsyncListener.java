package com.tingyao.ai.newapi.web.filter.stats;

import com.tingyao.ai.newapi.support.status.HttpConnectionStats;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;

import java.util.concurrent.atomic.AtomicBoolean;

/** 在 Servlet 异步请求真正结束时释放活跃连接计数。 */
class HttpConnectionStatsAsyncListener implements AsyncListener {

    private final HttpConnectionStats httpConnectionStats;
    private final AtomicBoolean released = new AtomicBoolean();

    HttpConnectionStatsAsyncListener(HttpConnectionStats httpConnectionStats) {
        this.httpConnectionStats = httpConnectionStats;
    }

    @Override
    public void onComplete(AsyncEvent event) {
        release();
    }

    @Override
    public void onTimeout(AsyncEvent event) {
        release();
    }

    @Override
    public void onError(AsyncEvent event) {
        release();
    }

    @Override
    public void onStartAsync(AsyncEvent event) {
        // Servlet 开启新异步周期后需要重新注册监听器。
        event.getAsyncContext().addListener(this);
    }

    void release() {
        if (released.compareAndSet(false, true)) {
            httpConnectionStats.connectionClosed();
        }
    }
}
