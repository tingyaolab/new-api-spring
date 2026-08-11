package com.tingyao.ai.newapi.bootstrap.init.systeminstance;

import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.systeminstance.SystemInstanceService;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
@Service
public class SystemInstanceReporterBootstrap implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(SystemInstanceReporterBootstrap.class);

    private static final long REPORT_INTERVAL_SECONDS = 30L;

    private final SystemInstanceService systemInstanceService;
    private final AtomicBoolean reporting = new AtomicBoolean(false);

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> reportFuture;

    public SystemInstanceReporterBootstrap(SystemInstanceService systemInstanceService) {
        this.systemInstanceService = systemInstanceService;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "system-instance-reporter");
            thread.setDaemon(true);
            return thread;
        });
        // Go 启动后立即上报一次
        reportOnceSafely();
        this.reportFuture = scheduler.scheduleAtFixedRate(
                this::reportOnceSafely,
                REPORT_INTERVAL_SECONDS,
                REPORT_INTERVAL_SECONDS,
                TimeUnit.SECONDS);
        log.info("System instance reporter started, intervalSeconds={}", REPORT_INTERVAL_SECONDS);
    }

    @PreDestroy
    public void shutdown() {
        if (reportFuture != null) {
            reportFuture.cancel(false);
        }
        if (scheduler != null) {
            // 关闭时等待正在执行的心跳退出
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(Duration.ofSeconds(5).toSeconds(), TimeUnit.SECONDS)) {
                    scheduler.shutdownNow();
                }
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                scheduler.shutdownNow();
            }
            log.info("System instance reporter stopped");
        }
    }

    private void reportOnceSafely() {
        if (!reporting.compareAndSet(false, true)) {
            // 避免慢心跳重叠写库
            return;
        }
        try {
            // 心跳失败不影响主服务存活
            systemInstanceService.reportCurrentInstance();
        } catch (RuntimeException exception) {
            log.warn("System instance report failed, reason={}", exception.getMessage());
        } finally {
            reporting.set(false);
        }
    }
}
