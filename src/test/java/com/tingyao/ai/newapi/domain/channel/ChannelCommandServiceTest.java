package com.tingyao.ai.newapi.domain.channel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelMultiKeyCommandSupport;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.web.dto.channel.ChannelCreateRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelPayloadRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelUpdateRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ChannelCommandServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private ChannelRepository channelRepository;
    private ChannelAbilityService channelAbilityService;
    private ChannelCacheRefreshService channelCacheRefreshService;
    private ChannelKeyCodec channelKeyCodec;
    private ChannelCommandService service;

    @BeforeEach
    void setUp() {
        channelRepository = mock(ChannelRepository.class);
        AbilityRepository abilityRepository = mock(AbilityRepository.class);
        channelAbilityService = mock(ChannelAbilityService.class);
        channelCacheRefreshService = mock(ChannelCacheRefreshService.class);
        channelKeyCodec = mock(ChannelKeyCodec.class);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(abilityRepository.isPersistenceAvailable()).thenReturn(true);
        service = new ChannelCommandService(
                channelRepository,
                abilityRepository,
                channelAbilityService,
                channelCacheRefreshService,
                mock(ChannelQueryService.class),
                channelKeyCodec,
                new ChannelMultiKeyCommandSupport(objectMapper, channelKeyCodec),
                objectMapper);
    }

    @Test
    void shouldCreateOneMultiKeyChannelForFrontendMultiToSingleMode() throws Exception {
        ChannelCreateRequest request = createRequest("multi_to_single", "first-key\n second-key\n", "voice");
        request.setMultiKeyMode("polling");

        int createdCount = service.createChannels(request);

        ArgumentCaptor<ChannelEntity> channelCaptor = ArgumentCaptor.forClass(ChannelEntity.class);
        verify(channelRepository).insert(channelCaptor.capture());
        ChannelEntity createdChannel = channelCaptor.getValue();
        JsonNode channelInfo = objectMapper.readTree(createdChannel.getChannelInfo());
        assertThat(createdCount).isEqualTo(1);
        assertThat(channelInfo.path("is_multi_key").asBoolean()).isTrue();
        assertThat(channelInfo.path("multi_key_size").asInt()).isEqualTo(2);
        assertThat(channelInfo.path("multi_key_mode").asText()).isEqualTo("polling");
        verify(channelKeyCodec).replace(createdChannel, "first-key\nsecond-key");
        verify(channelAbilityService).rebuildChannelAbilities(createdChannel);
        verify(channelCacheRefreshService).refresh();
    }

    @Test
    void shouldAppendDeduplicatedKeysForExistingMultiKeyChannel() throws Exception {
        ChannelEntity channel = channel(7, "voice", "{\"is_multi_key\":true,\"multi_key_size\":2,\"multi_key_mode\":\"random\"}");
        when(channelRepository.findById(7)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("first-key\nsecond-key");
        ChannelUpdateRequest request = new ChannelUpdateRequest();
        request.setId(7);
        request.setType(1);
        request.setName("voice");
        request.setKeyMode("append");
        request.setKey("second-key\nthird-key");

        service.updateChannel(request);

        JsonNode channelInfo = objectMapper.readTree(channel.getChannelInfo());
        verify(channelKeyCodec).replace(channel, "first-key\nsecond-key\nthird-key");
        assertThat(channelInfo.path("multi_key_size").asInt()).isEqualTo(3);
        verify(channelRepository).update(channel);
        verify(channelAbilityService).rebuildChannelAbilities(channel);
    }

    @Test
    void shouldCopyChannelAndResetQuotaAndBalanceByDefault() {
        ChannelEntity origin = channel(3, "origin", "{}");
        origin.setBalance(new BigDecimal("12.50"));
        origin.setUsedQuota(800L);
        origin.setTestTime(100L);
        origin.setResponseTime(50);
        when(channelRepository.findById(3)).thenReturn(Optional.of(origin));
        doAnswer(invocation -> {
            ChannelEntity clone = invocation.getArgument(0);
            clone.setId(4);
            return null;
        }).when(channelRepository).insert(any(ChannelEntity.class));

        Integer copiedChannelId = service.copyChannel(3, null, true);

        ArgumentCaptor<ChannelEntity> channelCaptor = ArgumentCaptor.forClass(ChannelEntity.class);
        verify(channelRepository).insert(channelCaptor.capture());
        ChannelEntity clone = channelCaptor.getValue();
        assertThat(copiedChannelId).isEqualTo(4);
        assertThat(clone.getName()).isEqualTo("origin_复制");
        assertThat(clone.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(clone.getUsedQuota()).isZero();
        assertThat(clone.getTestTime()).isZero();
        assertThat(clone.getResponseTime()).isZero();
        verify(channelAbilityService).rebuildChannelAbilities(clone);
        verify(channelCacheRefreshService).refresh();
    }

    @Test
    void shouldContinueRepairingWhenOneChannelAbilityRebuildFails() {
        ChannelEntity firstChannel = channel(1, "first", "{}");
        ChannelEntity secondChannel = channel(2, "second", "{}");
        when(channelRepository.listAll()).thenReturn(List.of(firstChannel, secondChannel));
        doThrow(new IllegalStateException("invalid models"))
                .when(channelAbilityService).rebuildChannelAbilities(firstChannel);

        ChannelAbilityRepairResult result = service.repairAllChannelAbilities();

        assertThat(result.getSuccess()).isEqualTo(1);
        assertThat(result.getFails()).isEqualTo(1);
        verify(channelAbilityService).rebuildChannelAbilities(secondChannel);
        verify(channelCacheRefreshService).refresh();
    }

    private ChannelCreateRequest createRequest(String mode, String key, String name) {
        ChannelPayloadRequest channel = new ChannelPayloadRequest();
        channel.setType(1);
        channel.setKey(key);
        channel.setName(name);
        channel.setModels("gpt-4o-mini");
        ChannelCreateRequest request = new ChannelCreateRequest();
        request.setMode(mode);
        request.setChannel(channel);
        return request;
    }

    private ChannelEntity channel(int id, String name, String channelInfo) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(id);
        channel.setType(1);
        channel.setName(name);
        channel.setStatus(ChannelConstants.STATUS_ENABLED);
        channel.setWeight(0);
        channel.setPriority(0L);
        channel.setAutoBan(1);
        channel.setBaseUrl("");
        channel.setChannelGroup(ChannelConstants.DEFAULT_GROUP);
        channel.setSettings("{}");
        channel.setChannelInfo(channelInfo);
        return channel;
    }
}
