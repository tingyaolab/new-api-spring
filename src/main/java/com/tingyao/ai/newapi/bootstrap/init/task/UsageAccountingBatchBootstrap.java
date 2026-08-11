package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.usage.UsageAccountingFlushService;
import com.tingyao.ai.newapi.domain.usage.UsageAccountingWriteService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** 启动安全范围的使用量批量落库任务。 */
@Service
public class UsageAccountingBatchBootstrap implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(UsageAccountingBatchBootstrap.class);
    private static final String BATCH_UPDATE_INTERVAL_OPTION = "BatchUpdateInterval";
    private static final int DEFAULT_INTERVAL_SECONDS = 5;
    private static final int MAX_INTERVAL_SECONDS = 3600;

    private final OptionService optionService;
    private final UsageAccountingWriteService writeService;
    private final UsageAccountingFlushService flushService;
    private final UserRepository userRepository;
    private final ChannelRepository channelRepository;

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> flushFuture;

    public UsageAccountingBatchBootstrap(OptionService optionService,
                                         UsageAccountingWriteService writeService,
                                         UsageAccountingFlushService flushService,
                                         UserRepository userRepository,
                                         ChannelRepository channelRepository) {
        this.optionService = optionService;
        this.writeService = writeService;
        this.flushService = flushService;
        this.userRepository = userRepository;
        this.channelRepository = channelRepository;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        if (!userRepository.isPersistenceAvailable()
                || !channelRepository.isPersistenceAvailable()) {
            log.info("Usage accounting batch updater skipped because persistence is unavailable");
            return;
        }
        int intervalSeconds = resolveIntervalSeconds();
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "usage-accounting-batch");
            thread.setDaemon(true);
            return thread;
        });
        flushFuture = scheduler.scheduleAtFixedRate(
                this::flushSafely, intervalSeconds, intervalSeconds, TimeUnit.SECONDS);
        log.info("Usage accounting batch updater started, enabled={}, intervalSeconds={}",
                writeService.isBatchUpdateEnabled(), intervalSeconds);
    }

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
        }
        int flushedEntries = flushService.flush();
        if (flushedEntries > 0) {
            log.info("Usage accounting shutdown flush completed, entryCount={}", flushedEntries);
        }
    }

    void flushSafely() {
        try {
            int flushedEntries = flushService.flush();
            if (flushedEntries > 0) {
                log.debug("Usage accounting batch flush completed, entryCount={}", flushedEntries);
            }
        } catch (RuntimeException exception) {
            log.warn("Usage accounting batch flush failed, reason={}", exception.getMessage());
        }
    }

    private int resolveIntervalSeconds() {
        int interval = optionService.getValue(BATCH_UPDATE_INTERVAL_OPTION)
                .map(this::parseInterval)
                .orElse(DEFAULT_INTERVAL_SECONDS);
        return Math.max(1, Math.min(interval, MAX_INTERVAL_SECONDS));
    }

    private int parseInterval(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return DEFAULT_INTERVAL_SECONDS;
        }
    }
}
