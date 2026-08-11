package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.channel.balance.ChannelBalanceService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** 按 CHANNEL_UPDATE_FREQUENCY 周期刷新全部渠道余额。 */
@Service
public class ChannelBalanceRefreshBootstrap implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(ChannelBalanceRefreshBootstrap.class);

    private final NewApiProperties newApiProperties;
    private final ChannelBalanceService channelBalanceService;

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> refreshFuture;

    public ChannelBalanceRefreshBootstrap(NewApiProperties newApiProperties,
                                          ChannelBalanceService channelBalanceService) {
        this.newApiProperties = newApiProperties;
        this.channelBalanceService = channelBalanceService;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.RUNTIME_STARTUP;
    }

    @Override
    public void run() {
        int intervalMinutes = newApiProperties.getChannelBalanceRefresh().getIntervalMinutes();
        if (intervalMinutes <= 0) {
            log.info("Channel balance auto-refresh skipped because no positive interval is configured");
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "channel-balance-refresh");
            thread.setDaemon(true);
            return thread;
        });
        refreshFuture = scheduler.scheduleAtFixedRate(
                this::refreshSafely,
                intervalMinutes,
                intervalMinutes,
                TimeUnit.MINUTES);
        log.info("Channel balance auto-refresh started, intervalMinutes={}", intervalMinutes);
    }

    @PreDestroy
    public void shutdown() {
        if (refreshFuture != null) {
            refreshFuture.cancel(false);
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
            log.info("Channel balance auto-refresh stopped");
        }
    }

    private void refreshSafely() {
        try {
            log.info("Channel balance auto-refresh cycle started");
            channelBalanceService.refreshAllChannels();
            log.info("Channel balance auto-refresh cycle completed");
        } catch (RuntimeException exception) {
            log.warn("Channel balance auto-refresh cycle failed, reason={}", exception.getMessage());
        }
    }
}
