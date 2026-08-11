package com.tingyao.ai.newapi.bootstrap.init.task;

import com.tingyao.ai.newapi.domain.channel.ChannelAbilityService;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheSnapshot;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChannelCacheBootstrapServiceTest {

    @Test
    void runCompletesWithoutRecoveryWhenInitialRefreshSucceeds() {
        ChannelCacheRefreshService refreshService = mock(ChannelCacheRefreshService.class);
        ChannelAbilityService abilityService = mock(ChannelAbilityService.class);
        when(refreshService.refresh()).thenReturn(ChannelCacheSnapshot.empty());
        ChannelCacheBootstrapService bootstrapService =
                new ChannelCacheBootstrapService(refreshService, abilityService);

        bootstrapService.run();

        verify(refreshService).refresh();
        verify(abilityService, never()).rebuildAllChannelAbilities();
    }

    @Test
    void runRebuildsAbilitiesAndRetriesOnceWhenInitialRefreshFails() {
        ChannelCacheRefreshService refreshService = mock(ChannelCacheRefreshService.class);
        ChannelAbilityService abilityService = mock(ChannelAbilityService.class);
        when(refreshService.refresh())
                .thenThrow(new IllegalStateException("invalid ability data"))
                .thenReturn(ChannelCacheSnapshot.empty());
        when(abilityService.rebuildAllChannelAbilities()).thenReturn(3);
        ChannelCacheBootstrapService bootstrapService =
                new ChannelCacheBootstrapService(refreshService, abilityService);

        bootstrapService.run();

        verify(refreshService, times(2)).refresh();
        verify(abilityService).rebuildAllChannelAbilities();
    }
}
