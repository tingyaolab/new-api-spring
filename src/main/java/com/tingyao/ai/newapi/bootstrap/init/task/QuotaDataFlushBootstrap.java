package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.quota.QuotaDataFlushService;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.repository.QuotaDataRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** 启动额度看板数据的周期落库循环。 */
@Service
public class QuotaDataFlushBootstrap implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(QuotaDataFlushBootstrap.class);
    private static final String DATA_EXPORT_ENABLED_OPTION = "DataExportEnabled";
    private static final String DATA_EXPORT_INTERVAL_OPTION = "DataExportInterval";
    private static final int DEFAULT_INTERVAL_MINUTES = 5;
    private static final int MAX_INTERVAL_MINUTES = 1440;

    private final OptionService optionService;
    private final QuotaDataFlushService quotaDataFlushService;
    private final QuotaDataRepository quotaDataRepository;
    private final AtomicBoolean stopping = new AtomicBoolean(false);

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> flushFuture;

    public QuotaDataFlushBootstrap(OptionService optionService,
                                   QuotaDataFlushService quotaDataFlushService,
                                   QuotaDataRepository quotaDataRepository) {
        this.optionService = optionService;
        this.quotaDataFlushService = quotaDataFlushService;
        this.quotaDataRepository = quotaDataRepository;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        if (!quotaDataRepository.isPersistenceAvailable()) {
            log.info("Quota data flush loop skipped because persistence is unavailable");
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "quota-data-flush");
            thread.setDaemon(true);
            return thread;
        });
        scheduleNextFlush();
        log.info("Quota data flush loop started, intervalMinutes={}", resolveIntervalMinutes());
    }

    @PreDestroy
    public void shutdown() {
        stopping.set(true);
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
        }
        // 对齐 Go 关停落库，保存尚未到达周期的聚合数据。
        if (isDataExportEnabled()) {
            int flushedCount = quotaDataFlushService.flush();
            log.info("Quota data shutdown flush completed, entryCount={}", flushedCount);
        }
    }

    void runFlushCycle() {
        try {
            if (isDataExportEnabled()) {
                int flushedCount = quotaDataFlushService.flush();
                if (flushedCount > 0) {
                    log.debug("Quota data flush completed, entryCount={}", flushedCount);
                }
            }
        } catch (RuntimeException exception) {
            log.warn("Quota data flush cycle failed, reason={}", exception.getMessage());
        } finally {
            scheduleNextFlush();
        }
    }

    private void scheduleNextFlush() {
        if (stopping.get() || scheduler == null || scheduler.isShutdown()) {
            return;
        }
        flushFuture = scheduler.schedule(this::runFlushCycle, resolveIntervalMinutes(), TimeUnit.MINUTES);
    }

    private boolean isDataExportEnabled() {
        return optionService.getValue(DATA_EXPORT_ENABLED_OPTION)
                .map(Boolean::parseBoolean)
                .orElse(true);
    }

    private int resolveIntervalMinutes() {
        int interval = optionService.getValue(DATA_EXPORT_INTERVAL_OPTION)
                .map(this::parseInterval)
                .orElse(DEFAULT_INTERVAL_MINUTES);
        return Math.max(1, Math.min(interval, MAX_INTERVAL_MINUTES));
    }

    private int parseInterval(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return DEFAULT_INTERVAL_MINUTES;
        }
    }
}
