package com.tingyao.ai.newapi.domain.channel.disable;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelAbilityService;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChannelRuntimeGovernanceServiceTest {

    private ChannelErrorClassifier channelErrorClassifier;
    private ChannelRepository channelRepository;
    private ChannelAbilityService channelAbilityService;
    private ChannelCacheRefreshService channelCacheRefreshService;
    private RootNotifier rootNotifier;
    private ObjectMapper objectMapper;
    private ChannelKeyRuntimeService channelKeyRuntimeService;
    private ChannelRuntimeGovernanceService service;

    @BeforeEach
    void setUp() {
        channelErrorClassifier = mock(ChannelErrorClassifier.class);
        channelRepository = mock(ChannelRepository.class);
        channelAbilityService = mock(ChannelAbilityService.class);
        channelCacheRefreshService = mock(ChannelCacheRefreshService.class);
        rootNotifier = mock(RootNotifier.class);
        objectMapper = new ObjectMapper();
        channelKeyRuntimeService = mock(ChannelKeyRuntimeService.class);
        service = new ChannelRuntimeGovernanceService(
                channelErrorClassifier,
                channelRepository,
                channelAbilityService,
                channelCacheRefreshService,
                rootNotifier,
                objectMapper,
                channelKeyRuntimeService);
    }

    @Test
    void handleChannelErrorShortCircuitsWhenClassifierRejects() {
        when(channelErrorClassifier.shouldDisable(any())).thenReturn(false);
        service.handleChannelError(baseContext(), "reason");
        verify(channelRepository, never()).findById(anyInt());
        verify(channelRepository, never()).updateStatusAndOtherInfo(anyInt(), anyInt(), anyString());
        verify(rootNotifier, never()).notifyRoot(anyString(), anyString(), anyString());
    }

    @Test
    void handleChannelErrorSkipsWhenChannelNotFound() {
        when(channelErrorClassifier.shouldDisable(any())).thenReturn(true);
        when(channelRepository.findById(1)).thenReturn(Optional.empty());
        service.handleChannelError(baseContext(), "reason");
        verify(channelRepository, never()).updateStatusAndOtherInfo(anyInt(), anyInt(), anyString());
        verify(rootNotifier, never()).notifyRoot(anyString(), anyString(), anyString());
    }

    @Test
    void handleChannelErrorSkipsWhenAlreadyAutoDisabled() {
        when(channelErrorClassifier.shouldDisable(any())).thenReturn(true);
        ChannelEntity channel = channel(ChannelConstants.STATUS_AUTO_DISABLED, null);
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel));
        service.handleChannelError(baseContext(), "reason");
        verify(channelRepository, never()).updateStatusAndOtherInfo(anyInt(), anyInt(), anyString());
    }

    @Test
    void handleChannelErrorPersistsStatusAndOtherInfoAndRefreshes() throws Exception {
        when(channelErrorClassifier.shouldDisable(any())).thenReturn(true);
        ChannelEntity channel = channel(ChannelConstants.STATUS_ENABLED,
                "{\"existing_field\":\"keep\"}");
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel));
        when(channelRepository.updateStatusAndOtherInfo(anyInt(), anyInt(), anyString())).thenReturn(true);

        service.handleChannelError(baseContext(), "upstream 401 unauthorized");

        ArgumentCaptor<String> otherInfoCaptor = ArgumentCaptor.forClass(String.class);
        verify(channelRepository).updateStatusAndOtherInfo(
                org.mockito.ArgumentMatchers.eq(1),
                org.mockito.ArgumentMatchers.eq(ChannelConstants.STATUS_AUTO_DISABLED),
                otherInfoCaptor.capture());
        Map<String, Object> parsed = objectMapper.readValue(otherInfoCaptor.getValue(),
                new TypeReference<Map<String, Object>>() {});
        assertThat(parsed).containsEntry("existing_field", "keep");
        assertThat(parsed).containsEntry("status_reason", "upstream 401 unauthorized");
        assertThat(parsed.get("status_time")).isInstanceOf(Number.class);

        verify(channelAbilityService).rebuildChannelAbilities(any());
        verify(channelCacheRefreshService).refresh();
        verify(rootNotifier).notifyRoot(org.mockito.ArgumentMatchers.eq("channel_update_1_3"),
                anyString(), anyString());
    }

    @Test
    void handleChannelErrorSkipsPostActionsWhenRepositoryReturnsFalse() {
        when(channelErrorClassifier.shouldDisable(any())).thenReturn(true);
        ChannelEntity channel = channel(ChannelConstants.STATUS_ENABLED, "{}");
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel));
        when(channelRepository.updateStatusAndOtherInfo(anyInt(), anyInt(), anyString())).thenReturn(false);

        service.handleChannelError(baseContext(), "reason");

        verify(channelAbilityService, never()).rebuildChannelAbilities(any());
        verify(channelCacheRefreshService, never()).refresh();
        verify(rootNotifier, never()).notifyRoot(anyString(), anyString(), anyString());
    }

    private ChannelDisableContext baseContext() {
        return ChannelDisableContext.builder()
                .channelId(1)
                .channelType(1)
                .channelName("test-channel")
                .autoBan(true)
                .upstreamStatusCode(401)
                .upstreamErrorType("channel:invalid_key")
                .errorMessage("unauthorized")
                .build();
    }

    private ChannelEntity channel(int status, String otherInfo) {
        ChannelEntity entity = new ChannelEntity();
        entity.setId(1);
        entity.setType(1);
        entity.setName("test-channel");
        entity.setStatus(status);
        entity.setAutoBan(1);
        entity.setOtherInfo(otherInfo);
        return entity;
    }
}
