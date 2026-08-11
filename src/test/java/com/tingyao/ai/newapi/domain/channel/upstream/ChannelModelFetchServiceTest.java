package com.tingyao.ai.newapi.domain.channel.upstream;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChannelModelFetchServiceTest {

    @Test
    void fetchPersistedChannelModelsUsesStoredChannel() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelUpstreamModelClient upstreamModelClient = mock(ChannelUpstreamModelClient.class);
        ChannelModelFetchService service = new ChannelModelFetchService(channelRepository, upstreamModelClient);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(12);
        when(channelRepository.findById(12)).thenReturn(Optional.of(channel));
        when(upstreamModelClient.fetchModelIds(channel)).thenReturn(List.of("gpt-4o"));

        List<String> modelIds = service.fetchPersistedChannelModels(12);

        assertThat(modelIds).containsExactly("gpt-4o");
        verify(upstreamModelClient).fetchModelIds(channel);
    }

    @Test
    void fetchProbeModelsUsesFirstKeyLine() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelUpstreamModelClient upstreamModelClient = mock(ChannelUpstreamModelClient.class);
        ChannelModelFetchService service = new ChannelModelFetchService(channelRepository, upstreamModelClient);
        ArgumentCaptor<ChannelEntity> channelCaptor = ArgumentCaptor.forClass(ChannelEntity.class);
        when(upstreamModelClient.fetchModelIdsForProbe(channelCaptor.capture())).thenReturn(List.of("qwen-plus"));

        List<String> modelIds = service.fetchProbeModels(17, " sk-first \nsk-second ", "https://dashscope.aliyuncs.com");

        ChannelEntity channel = channelCaptor.getValue();
        assertThat(modelIds).containsExactly("qwen-plus");
        assertThat(channel.getType()).isEqualTo(17);
        assertThat(channel.getBaseUrl()).isEqualTo("https://dashscope.aliyuncs.com");
        assertThat(channel.getKeyCiphertext()).isEqualTo("sk-first");
        assertThat(channel.getKeyNonce()).isNull();
    }
}
