package com.tingyao.ai.newapi.bootstrap.init.sync;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RuntimeSnapshotSyncBootstrapTest {

    @Test
    void syncSafelyRefreshesAllRuntimeSnapshots() {
        ChannelCacheRefreshService channelService = mock(ChannelCacheRefreshService.class);
        OptionService optionService = mock(OptionService.class);
        AuthzService authzService = mock(AuthzService.class);
        RuntimeSnapshotSyncBootstrap bootstrap = new RuntimeSnapshotSyncBootstrap(
                new NewApiProperties(), channelService, optionService, authzService);

        bootstrap.syncSafely();

        verify(channelService).refresh();
        verify(optionService).refresh();
        verify(authzService).refreshPolicySnapshot();
    }

    @Test
    void syncSafelyContinuesWhenOneSnapshotRefreshFails() {
        ChannelCacheRefreshService channelService = mock(ChannelCacheRefreshService.class);
        OptionService optionService = mock(OptionService.class);
        AuthzService authzService = mock(AuthzService.class);
        when(channelService.refresh()).thenThrow(new IllegalStateException("database unavailable"));
        RuntimeSnapshotSyncBootstrap bootstrap = new RuntimeSnapshotSyncBootstrap(
                new NewApiProperties(), channelService, optionService, authzService);

        bootstrap.syncSafely();

        verify(optionService).refresh();
        verify(authzService).refreshPolicySnapshot();
    }

    @Test
    void runSkipsSchedulerWhenSyncIsDisabled() {
        NewApiProperties properties = new NewApiProperties();
        properties.getRuntimeSync().setIntervalSeconds(0);
        ChannelCacheRefreshService channelService = mock(ChannelCacheRefreshService.class);
        OptionService optionService = mock(OptionService.class);
        AuthzService authzService = mock(AuthzService.class);
        RuntimeSnapshotSyncBootstrap bootstrap = new RuntimeSnapshotSyncBootstrap(
                properties, channelService, optionService, authzService);

        bootstrap.run();

        verify(channelService, never()).refresh();
        verify(optionService, never()).refresh();
        verify(authzService, never()).refreshPolicySnapshot();
    }
}
