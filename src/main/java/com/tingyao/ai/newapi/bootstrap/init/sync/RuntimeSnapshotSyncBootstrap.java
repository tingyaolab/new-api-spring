package com.tingyao.ai.newapi.bootstrap.init.sync;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** 周期同步多节点共享数据库对应的本地运行时快照。 */
@Service
public class RuntimeSnapshotSyncBootstrap implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(RuntimeSnapshotSyncBootstrap.class);

    private final NewApiProperties newApiProperties;
    private final ChannelCacheRefreshService channelCacheRefreshService;
    private final OptionService optionService;
    private final AuthzService authzService;

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> syncFuture;

    public RuntimeSnapshotSyncBootstrap(NewApiProperties newApiProperties,
                                        ChannelCacheRefreshService channelCacheRefreshService,
                                        OptionService optionService,
                                        AuthzService authzService) {
        this.newApiProperties = newApiProperties;
        this.channelCacheRefreshService = channelCacheRefreshService;
        this.optionService = optionService;
        this.authzService = authzService;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        int intervalSeconds = newApiProperties.getRuntimeSync().getIntervalSeconds();
        if (intervalSeconds <= 0) {
            log.info("Runtime snapshot sync skipped because no positive interval is configured");
            return;
        }
        if (scheduler != null) {
            log.warn("Runtime snapshot sync start skipped because scheduler is already running");
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "runtime-snapshot-sync");
            thread.setDaemon(true);
            return thread;
        });
        // Go 启动后先等待一个周期，启动阶段已经完成首次快照加载。
        syncFuture = scheduler.scheduleWithFixedDelay(
                this::syncSafely, intervalSeconds, intervalSeconds, TimeUnit.SECONDS);
        log.info("Runtime snapshot sync started, intervalSeconds={}", intervalSeconds);
    }

    @PreDestroy
    public void shutdown() {
        if (syncFuture != null) {
            syncFuture.cancel(false);
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
            log.info("Runtime snapshot sync stopped");
        }
    }

    void syncSafely() {
        refreshChannelCache();
        refreshOptions();
        refreshAuthzPolicy();
    }

    private void refreshChannelCache() {
        try {
            channelCacheRefreshService.refresh();
        } catch (RuntimeException exception) {
            log.warn("Runtime channel cache sync failed, reason={}", exception.getMessage());
        }
    }

    private void refreshOptions() {
        try {
            optionService.refresh();
        } catch (RuntimeException exception) {
            log.warn("Runtime option sync failed, reason={}", exception.getMessage());
        }
    }

    private void refreshAuthzPolicy() {
        try {
            authzService.refreshPolicySnapshot();
        } catch (RuntimeException exception) {
            log.warn("Runtime authz policy sync failed, reason={}", exception.getMessage());
        }
    }
}
