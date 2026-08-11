package com.tingyao.ai.newapi.bootstrap.init.task;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
/**
 * 渠道自动禁用异步执行器
 * 对齐 Go controller/relay.go processChannelError 中 gopool.Go(...) 的异步语义
 * 独立线程池，避免与 relay 主链或 flush loop 争用；符合并发组件独立封装规范
 */
@Component
public class ChannelDisableExecutorBootstrap {

    private static final Logger log = LoggerFactory.getLogger(ChannelDisableExecutorBootstrap.class);

    /** 线程池核心线程数：自动禁用属于低频任务，2 个已足够 */
    private static final int CORE_POOL_SIZE = 2;

    /** 队列容量：短时间集中失败最多缓存 128 个任务，超出直接丢弃避免 OOM */
    private static final int QUEUE_CAPACITY = 128;

    private final ExecutorService executor;

    public ChannelDisableExecutorBootstrap() {
        ThreadFactory threadFactory = createDaemonThreadFactory("channel-disable-worker");
        this.executor = new ThreadPoolExecutor(
                CORE_POOL_SIZE,
                CORE_POOL_SIZE,
                0L,
                TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(QUEUE_CAPACITY),
                threadFactory,
                new ThreadPoolExecutor.DiscardPolicy());
    }

    public void submit(Runnable task) {
        if (task == null) {
            return;
        }
        try {
            executor.submit(task);
        } catch (RuntimeException exception) {
            log.warn("Channel disable task submit failed, reason={}", exception.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
        log.info("Channel disable executor stopped");
    }

    private ThreadFactory createDaemonThreadFactory(String threadNamePrefix) {
        return new ThreadFactory() {
            private int counter = 0;

            @Override
            public synchronized Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, threadNamePrefix + "-" + (++counter));
                thread.setDaemon(true);
                return thread;
            }
        };
    }
}
