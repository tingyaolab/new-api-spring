package com.tingyao.ai.newapi.domain.billing.sync;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import org.springframework.stereotype.Component;

/** 集中管理倍率同步的有限并发请求。 */
@Component
public class RatioSyncExecutor {

    private final ExecutorService executor = Executors.newFixedThreadPool(8, createThreadFactory());

    public ExecutorService getExecutor() {
        return executor;
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    private ThreadFactory createThreadFactory() {
        return runnable -> {
            Thread thread = new Thread(runnable, "ratio-sync-worker");
            thread.setDaemon(true);
            return thread;
        };
    }
}
