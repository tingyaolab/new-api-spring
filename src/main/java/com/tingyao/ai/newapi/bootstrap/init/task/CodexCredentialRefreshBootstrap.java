package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.channel.codex.CodexCredentialAutoRefreshService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** 仅在 Master 节点启动 Codex 凭证自动刷新任务。 */
@Service
public class CodexCredentialRefreshBootstrap implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(CodexCredentialRefreshBootstrap.class);
    private static final long REFRESH_INTERVAL_MINUTES = 10L;

    private final NewApiProperties newApiProperties;
    private final ChannelRepository channelRepository;
    private final CodexCredentialAutoRefreshService autoRefreshService;

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> refreshFuture;

    public CodexCredentialRefreshBootstrap(NewApiProperties newApiProperties,
                                           ChannelRepository channelRepository,
                                           CodexCredentialAutoRefreshService autoRefreshService) {
        this.newApiProperties = newApiProperties;
        this.channelRepository = channelRepository;
        this.autoRefreshService = autoRefreshService;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        if (!newApiProperties.getSystemTask().isMasterNode() || !channelRepository.isPersistenceAvailable()) {
            log.info("Codex credential auto-refresh skipped because this node is not eligible");
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "codex-credential-refresh");
            thread.setDaemon(true);
            return thread;
        });
        runSafely();
        refreshFuture = scheduler.scheduleAtFixedRate(
                this::runSafely,
                REFRESH_INTERVAL_MINUTES,
                REFRESH_INTERVAL_MINUTES,
                TimeUnit.MINUTES);
        log.info("Codex credential auto-refresh started, intervalMinutes={}", REFRESH_INTERVAL_MINUTES);
    }

    @PreDestroy
    public void shutdown() {
        if (refreshFuture != null) {
            refreshFuture.cancel(false);
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
            log.info("Codex credential auto-refresh stopped");
        }
    }

    private void runSafely() {
        try {
            int refreshedCount = autoRefreshService.refreshExpiringCredentials();
            if (refreshedCount > 0) {
                log.info("Codex credential auto-refresh completed, refreshedCount={}", refreshedCount);
            }
        } catch (RuntimeException exception) {
            log.warn("Codex credential auto-refresh cycle failed, reason={}", exception.getMessage());
        }
    }
}
