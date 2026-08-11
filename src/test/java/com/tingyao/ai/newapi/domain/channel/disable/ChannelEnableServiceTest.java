package com.tingyao.ai.newapi.domain.channel.disable;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelAbilityService;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.option.OptionService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChannelEnableServiceTest {

    private ChannelRepository channelRepository;
    private ChannelAbilityService channelAbilityService;
    private ChannelCacheRefreshService channelCacheRefreshService;
    private RootNotifier rootNotifier;
    private OptionService optionService;
    private ObjectMapper objectMapper;
    private ChannelKeyRuntimeService channelKeyRuntimeService;
    private ChannelEnableService service;

    @BeforeEach
    void setUp() {
        channelRepository = mock(ChannelRepository.class);
        channelAbilityService = mock(ChannelAbilityService.class);
        channelCacheRefreshService = mock(ChannelCacheRefreshService.class);
        rootNotifier = mock(RootNotifier.class);
        optionService = mock(OptionService.class);
        objectMapper = new ObjectMapper();
        channelKeyRuntimeService = mock(ChannelKeyRuntimeService.class);
        service = new ChannelEnableService(
                channelRepository,
                channelAbilityService,
                channelCacheRefreshService,
                rootNotifier,
                optionService,
                objectMapper,
                channelKeyRuntimeService);
    }

    @Test
    void enableIfEligibleShortCircuitsWhenSwitchOff() {
        when(optionService.getValue("AutomaticEnableChannelEnabled")).thenReturn(Optional.of("false"));
        boolean changed = service.enableIfEligible(1, true);
        assertThat(changed).isFalse();
        verify(channelRepository, never()).updateStatusAndOtherInfo(anyInt(), anyInt(), anyString());
    }

    @Test
    void enableIfEligibleShortCircuitsWhenTestFailed() {
        when(optionService.getValue("AutomaticEnableChannelEnabled")).thenReturn(Optional.of("true"));
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(ChannelConstants.STATUS_AUTO_DISABLED, null)));
        boolean changed = service.enableIfEligible(1, false);
        assertThat(changed).isFalse();
        verify(channelRepository, never()).updateStatusAndOtherInfo(anyInt(), anyInt(), anyString());
    }

    @Test
    void enableIfEligibleSkipsWhenChannelNotFound() {
        when(optionService.getValue("AutomaticEnableChannelEnabled")).thenReturn(Optional.of("true"));
        when(channelRepository.findById(1)).thenReturn(Optional.empty());
        boolean changed = service.enableIfEligible(1, true);
        assertThat(changed).isFalse();
    }

    @Test
    void enableIfEligibleSkipsWhenManuallyDisabled() {
        // 人工禁用不能被自动恢复，严格对齐 Go ShouldEnableChannel
        when(optionService.getValue("AutomaticEnableChannelEnabled")).thenReturn(Optional.of("true"));
        when(channelRepository.findById(1))
                .thenReturn(Optional.of(channel(ChannelConstants.STATUS_MANUAL_DISABLED, null)));
        boolean changed = service.enableIfEligible(1, true);
        assertThat(changed).isFalse();
        verify(channelRepository, never()).updateStatusAndOtherInfo(anyInt(), anyInt(), anyString());
    }

    @Test
    void enableIfEligibleSkipsWhenAlreadyEnabled() {
        when(optionService.getValue("AutomaticEnableChannelEnabled")).thenReturn(Optional.of("true"));
        when(channelRepository.findById(1))
                .thenReturn(Optional.of(channel(ChannelConstants.STATUS_ENABLED, null)));
        boolean changed = service.enableIfEligible(1, true);
        assertThat(changed).isFalse();
    }

    @Test
    void enableIfEligibleRestoresChannelClearsStatusReasonAndRefreshes() throws Exception {
        when(optionService.getValue("AutomaticEnableChannelEnabled")).thenReturn(Optional.of("true"));
        ChannelEntity channel = channel(ChannelConstants.STATUS_AUTO_DISABLED,
                "{\"status_reason\":\"upstream 401\",\"status_time\":1700000000,\"keep_field\":\"kv\"}");
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel));
        when(channelRepository.updateStatusAndOtherInfo(anyInt(), anyInt(), anyString())).thenReturn(true);

        boolean changed = service.enableIfEligible(1, true);

        assertThat(changed).isTrue();
        ArgumentCaptor<String> otherInfoCaptor = ArgumentCaptor.forClass(String.class);
        verify(channelRepository).updateStatusAndOtherInfo(eq(1), eq(ChannelConstants.STATUS_ENABLED), otherInfoCaptor.capture());
        Map<String, Object> parsed = objectMapper.readValue(otherInfoCaptor.getValue(),
                new TypeReference<Map<String, Object>>() {});
        assertThat(parsed).containsEntry("status_reason", "");
        assertThat(parsed).containsEntry("keep_field", "kv");
        assertThat(parsed).containsEntry("status_time", 1700000000);

        verify(channelAbilityService).rebuildChannelAbilities(any());
        verify(channelCacheRefreshService).refresh();
        verify(rootNotifier).notifyRoot(eq("channel_update_1_1"), anyString(), anyString());
    }

    @Test
    void enableIfEligibleSkipsPostActionsWhenRepositoryReturnsFalse() {
        when(optionService.getValue("AutomaticEnableChannelEnabled")).thenReturn(Optional.of("true"));
        ChannelEntity channel = channel(ChannelConstants.STATUS_AUTO_DISABLED, "{}");
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel));
        when(channelRepository.updateStatusAndOtherInfo(anyInt(), anyInt(), anyString())).thenReturn(false);

        boolean changed = service.enableIfEligible(1, true);

        assertThat(changed).isFalse();
        verify(channelAbilityService, never()).rebuildChannelAbilities(any());
        verify(channelCacheRefreshService, never()).refresh();
        verify(rootNotifier, never()).notifyRoot(anyString(), anyString(), anyString());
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
