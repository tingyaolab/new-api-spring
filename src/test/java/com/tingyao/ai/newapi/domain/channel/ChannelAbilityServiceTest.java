package com.tingyao.ai.newapi.domain.channel;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChannelAbilityServiceTest {

    @Test
    void rebuildAllDeletesStaleAbilitiesBeforeRebuildingEveryChannel() {
        AbilityRepository abilityRepository = mock(AbilityRepository.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelEntity firstChannel = channel(1, "gpt-4o");
        ChannelEntity secondChannel = channel(2, "gpt-4.1");
        when(channelRepository.listAllChannels()).thenReturn(List.of(firstChannel, secondChannel));
        ChannelAbilityService service = new ChannelAbilityService(abilityRepository, channelRepository);

        service.rebuildAllChannelAbilities();

        InOrder order = inOrder(abilityRepository);
        order.verify(abilityRepository).deleteAll();
        order.verify(abilityRepository).replaceChannelAbilities(org.mockito.ArgumentMatchers.eq(1), anyList());
        order.verify(abilityRepository).replaceChannelAbilities(org.mockito.ArgumentMatchers.eq(2), anyList());
    }

    private ChannelEntity channel(int id, String model) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(id);
        channel.setModels(model);
        channel.setChannelGroup(ChannelConstants.DEFAULT_GROUP);
        return channel;
    }
}
