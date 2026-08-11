package com.tingyao.ai.newapi.domain.model.sync;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import org.springframework.stereotype.Component;

/** 集中管理上游模型和供应商元数据的并发下载。 */
@Component
public class ModelSyncExecutor {

    private final ExecutorService executor = Executors.newFixedThreadPool(2, createThreadFactory());

    public ExecutorService getExecutor() {
        return executor;
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    private ThreadFactory createThreadFactory() {
        return runnable -> {
            Thread thread = new Thread(runnable, "model-sync-worker");
            thread.setDaemon(true);
            return thread;
        };
    }
}
