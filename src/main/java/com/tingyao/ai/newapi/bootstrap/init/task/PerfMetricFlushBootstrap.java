package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.perf.PerfMetricFlushService;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
/**
 * 性能采样 flush 调度启动器
 * 对应 Go pkg/perf_metrics/metrics.go 的 Init() + flushLoop()
 * 采用独立单线程调度器，避免与业务线程争用
 */
@Service
public class PerfMetricFlushBootstrap implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(PerfMetricFlushBootstrap.class);

    /** 最小 flush 间隔（分钟），Go 端未强制下限但需防御 <=0 */
    private static final int MIN_INTERVAL_MINUTES = 1;

    private final NewApiProperties newApiProperties;
    private final PerfMetricFlushService perfMetricFlushService;

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> flushFuture;

    public PerfMetricFlushBootstrap(NewApiProperties newApiProperties,
                                    PerfMetricFlushService perfMetricFlushService) {
        this.newApiProperties = newApiProperties;
        this.perfMetricFlushService = perfMetricFlushService;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        NewApiProperties.PerfMetrics perfMetrics = newApiProperties.getPerfMetrics();
        if (!perfMetrics.isEnabled()) {
            log.info("Perf metrics flush loop skipped because perf metrics is disabled");
            return;
        }
        int intervalMinutes = Math.max(perfMetrics.getFlushIntervalMinutes(), MIN_INTERVAL_MINUTES);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "perf-metric-flush");
            thread.setDaemon(true);
            return thread;
        });
        this.flushFuture = scheduler.scheduleAtFixedRate(this::runFlushCycle,
                intervalMinutes,
                intervalMinutes,
                TimeUnit.MINUTES);
        log.info("Perf metrics flush loop started, intervalMinutes={}, bucketTime={}, retentionDays={}",
                intervalMinutes,
                perfMetrics.getBucketTime(),
                perfMetrics.getRetentionDays());
    }

    /**
     * Spring 关闭时释放调度线程
     */
    @PreDestroy
    public void shutdown() {
        if (flushFuture != null) {
            flushFuture.cancel(false);
        }
        if (scheduler != null) {
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                    scheduler.shutdownNow();
                }
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                scheduler.shutdownNow();
            }
            log.info("Perf metrics flush loop stopped");
        }
    }

    private void runFlushCycle() {
        try {
            perfMetricFlushService.flushCompletedBuckets();
            perfMetricFlushService.cleanupExpiredMetrics();
        } catch (RuntimeException exception) {
            log.warn("Perf metrics flush cycle failed, reason={}", exception.getMessage());
        }
    }
}
