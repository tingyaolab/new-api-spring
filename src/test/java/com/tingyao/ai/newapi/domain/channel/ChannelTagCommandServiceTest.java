package com.tingyao.ai.newapi.domain.channel;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelMultiKeyCommandSupport;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChannelTagCommandServiceTest {

    @Test
    void shouldRebuildAbilitiesAndRefreshAfterEnablingTag() {
        ChannelRepository channelRepository = availableChannelRepository();
        AbilityRepository abilityRepository = availableAbilityRepository();
        ChannelAbilityService abilityService = mock(ChannelAbilityService.class);
        ChannelCacheRefreshService cacheRefreshService = mock(ChannelCacheRefreshService.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(7);
        when(channelRepository.listByTag("voice")).thenReturn(List.of(channel));
        ChannelCommandService service = service(channelRepository, abilityRepository, abilityService, cacheRefreshService);

        service.updateChannelsStatusByTag("voice", true);

        verify(channelRepository).updateStatusByTag("voice", ChannelConstants.STATUS_ENABLED);
        verify(abilityService).rebuildChannelAbilities(channel);
        verify(cacheRefreshService).refresh();
    }

    @Test
    void shouldRebuildAbilitiesAndRefreshAfterBatchTagUpdate() {
        ChannelRepository channelRepository = availableChannelRepository();
        AbilityRepository abilityRepository = availableAbilityRepository();
        ChannelAbilityService abilityService = mock(ChannelAbilityService.class);
        ChannelCacheRefreshService cacheRefreshService = mock(ChannelCacheRefreshService.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(8);
        List<Integer> ids = List.of(8, 9);
        when(channelRepository.listByIds(ids)).thenReturn(List.of(channel));
        ChannelCommandService service = service(channelRepository, abilityRepository, abilityService, cacheRefreshService);

        service.updateChannelsTag(ids, null);

        verify(channelRepository).updateTagByIds(ids, null);
        verify(abilityService).rebuildChannelAbilities(channel);
        verify(cacheRefreshService).refresh();
    }

    private ChannelCommandService service(ChannelRepository channelRepository,
                                          AbilityRepository abilityRepository,
                                          ChannelAbilityService abilityService,
                                          ChannelCacheRefreshService cacheRefreshService) {
        return new ChannelCommandService(
                channelRepository,
                abilityRepository,
                abilityService,
                cacheRefreshService,
                mock(ChannelQueryService.class),
                mock(ChannelKeyCodec.class),
                mock(ChannelMultiKeyCommandSupport.class),
                new ObjectMapper());
    }

    private ChannelRepository availableChannelRepository() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        return channelRepository;
    }

    private AbilityRepository availableAbilityRepository() {
        AbilityRepository abilityRepository = mock(AbilityRepository.class);
        when(abilityRepository.isPersistenceAvailable()).thenReturn(true);
        return abilityRepository;
    }
}
