package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupHook;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheSnapshot;
import com.tingyao.ai.newapi.domain.channel.ChannelAbilityService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
@Service
public class ChannelCacheBootstrapService implements StartupHook {

    private static final Logger log = LoggerFactory.getLogger(ChannelCacheBootstrapService.class);

    private final ChannelCacheRefreshService channelCacheRefreshService;
    private final ChannelAbilityService channelAbilityService;

    public ChannelCacheBootstrapService(ChannelCacheRefreshService channelCacheRefreshService,
                                        ChannelAbilityService channelAbilityService) {
        this.channelCacheRefreshService = channelCacheRefreshService;
        this.channelAbilityService = channelAbilityService;
    }

    @Override
    public StartupStage stage() {
        return StartupStage.CHANNEL_CACHE_BOOTSTRAP;
    }

    @Override
    public void run() {
        ChannelCacheSnapshot snapshot;
        try {
            snapshot = channelCacheRefreshService.refresh();
        } catch (RuntimeException firstException) {
            log.warn("Channel cache bootstrap failed, rebuilding abilities and retrying once, reason={}",
                    firstException.getMessage());
            int rebuiltChannelCount = channelAbilityService.rebuildAllChannelAbilities();
            snapshot = channelCacheRefreshService.refresh();
            log.info("Channel ability recovery completed, rebuiltChannelCount={}", rebuiltChannelCount);
        }
        log.info(
                "Channel cache bootstrap completed, channelCount={}, abilityCount={}, routeCount={}",
                snapshot.getChannelCount(),
                snapshot.getAbilityCount(),
                snapshot.getRouteCount()
        );
    }
}
