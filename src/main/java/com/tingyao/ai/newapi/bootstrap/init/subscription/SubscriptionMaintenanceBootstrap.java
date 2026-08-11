package com.tingyao.ai.newapi.bootstrap.init.subscription;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.subscription.lifecycle.SubscriptionLifecycleService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** 启动仅 Master 节点运行的订阅生命周期维护循环。 */
@Service
public class SubscriptionMaintenanceBootstrap implements StartupHook {

    private static final Logger LOGGER = LoggerFactory.getLogger(SubscriptionMaintenanceBootstrap.class);
    private static final long TICK_INTERVAL_SECONDS = 60L;
    private static final int BATCH_SIZE = 300;
    private static final long CLEANUP_INTERVAL_SECONDS = 30L * 60;
    private static final long PRE_CONSUME_RETENTION_SECONDS = 7L * 24 * 60 * 60;

    private final NewApiProperties newApiProperties;
    private final SubscriptionLifecycleService subscriptionLifecycleService;
    private final Clock clock;
    private final AtomicBoolean started = new AtomicBoolean(false);
    private final AtomicBoolean maintenanceRunning = new AtomicBoolean(false);
    private final AtomicLong cleanupLastSeconds = new AtomicLong(0L);

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> maintenanceFuture;

    public SubscriptionMaintenanceBootstrap(NewApiProperties newApiProperties,
                                            SubscriptionLifecycleService subscriptionLifecycleService,
                                            Clock clock) {
        this.newApiProperties = newApiProperties;
        this.subscriptionLifecycleService = subscriptionLifecycleService;
        this.clock = clock;
    }

    @Override
    public StartupStage stage() {
        // 在基础设施与选项初始化完成后再开启数据库维护循环。
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        // 对齐 Go sync.Once：启动阶段只尝试初始化一次。
        if (!started.compareAndSet(false, true)) {
            return;
        }
        if (!newApiProperties.getSystemTask().isMasterNode()) {
            // 复用现有节点角色配置，非 Master 不创建任何维护线程。
            LOGGER.info("Subscription maintenance skipped because this node is not master");
            return;
        }
        if (!subscriptionLifecycleService.isPersistenceAvailable()) {
            LOGGER.info("Subscription maintenance skipped because persistence is unavailable");
            return;
        }

        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "subscription-maintenance");
            thread.setDaemon(true);
            return thread;
        });
        // Go 在启动定时器前先执行一轮维护。
        runSubscriptionMaintenanceSafely();
        maintenanceFuture = scheduler.scheduleAtFixedRate(
                this::runSubscriptionMaintenanceSafely,
                TICK_INTERVAL_SECONDS,
                TICK_INTERVAL_SECONDS,
                TimeUnit.SECONDS);
        LOGGER.info("Subscription maintenance started, tickIntervalSeconds={}", TICK_INTERVAL_SECONDS);
    }

    @PreDestroy
    public void shutdown() {
        if (maintenanceFuture != null) {
            maintenanceFuture.cancel(false);
        }
        if (scheduler == null) {
            return;
        }
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(Duration.ofSeconds(5).toSeconds(), TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            scheduler.shutdownNow();
        }
        LOGGER.info("Subscription maintenance stopped");
    }

    void runSubscriptionMaintenanceOnce() {
        if (!maintenanceRunning.compareAndSet(false, true)) {
            return;
        }
        try {
            int totalExpired = runBatches(subscriptionLifecycleService::expireDueSubscriptions);
            int totalReset = runBatches(subscriptionLifecycleService::resetDueSubscriptions);
            cleanupPreConsumeRecordsIfDue();
            if (totalExpired > 0 || totalReset > 0) {
                LOGGER.debug("Subscription maintenance completed, resetCount={}, expiredCount={}",
                        totalReset, totalExpired);
            }
        } finally {
            maintenanceRunning.set(false);
        }
    }

    private void runSubscriptionMaintenanceSafely() {
        try {
            runSubscriptionMaintenanceOnce();
        } catch (RuntimeException exception) {
            // 单轮失败不能终止后续的固定频率维护。
            LOGGER.warn("Subscription maintenance failed, reason={}", exception.getMessage());
        }
    }

    private int runBatches(SubscriptionBatchProcessor processor) {
        int totalProcessed = 0;
        while (true) {
            int processedCount = processor.process(BATCH_SIZE);
            if (processedCount == 0) {
                return totalProcessed;
            }
            totalProcessed += processedCount;
            // 不足一批说明当前扫描条件已没有更多候选。
            if (processedCount < BATCH_SIZE) {
                return totalProcessed;
            }
        }
    }

    private void cleanupPreConsumeRecordsIfDue() {
        long now = clock.instant().getEpochSecond();
        long lastCleanup = cleanupLastSeconds.get();
        if (now - lastCleanup < CLEANUP_INTERVAL_SECONDS) {
            return;
        }
        subscriptionLifecycleService.cleanupPreConsumeRecords(PRE_CONSUME_RETENTION_SECONDS);
        // 只有清理调用成功才推进本地检查时间。
        cleanupLastSeconds.set(now);
    }

    @FunctionalInterface
    private interface SubscriptionBatchProcessor {

        int process(int batchSize);
    }
}
