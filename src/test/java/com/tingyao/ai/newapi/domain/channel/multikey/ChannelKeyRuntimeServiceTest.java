package com.tingyao.ai.newapi.domain.channel.multikey;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChannelKeyRuntimeServiceTest {

    private ChannelKeyCodec channelKeyCodec;
    private ChannelRepository channelRepository;
    private ChannelCacheRefreshService channelCacheRefreshService;
    private ChannelKeyRuntimeService service;

    @BeforeEach
    void setUp() {
        channelKeyCodec = mock(ChannelKeyCodec.class);
        channelRepository = mock(ChannelRepository.class);
        channelCacheRefreshService = mock(ChannelCacheRefreshService.class);
        service = new ChannelKeyRuntimeService(
                channelKeyCodec,
                channelRepository,
                new ObjectMapper(),
                channelCacheRefreshService);
    }

    @Test
    void selectPollingSkipsDisabledKeyAndAdvancesIndex() {
        ChannelEntity channel = channel("{\"is_multi_key\":true,\"multi_key_mode\":\"polling\",\"multi_key_polling_index\":0,\"multi_key_status_list\":{\"0\":3}}");
        when(channelKeyCodec.decode(channel)).thenReturn("key-a\nkey-b\nkey-c");

        ChannelKeySelection selection = service.select(channel);

        assertThat(selection.getKey()).isEqualTo("key-b");
        assertThat(selection.getKeyIndex()).isEqualTo(1);
        verify(channelRepository).updateChannelInfo(eq(channel.getId()), anyString());
    }

    @Test
    void selectRejectsChannelWhenAllKeysDisabled() {
        ChannelEntity channel = channel("{\"is_multi_key\":true,\"multi_key_status_list\":{\"0\":2,\"1\":3}}");
        when(channelKeyCodec.decode(channel)).thenReturn("key-a\nkey-b");

        assertThatThrownBy(() -> service.select(channel)).isInstanceOf(BusinessException.class);
    }

    @Test
    void disableSelectedKeyRecordsOnlyKeyLevelState() {
        ChannelEntity channel = channel("{\"is_multi_key\":true,\"multi_key_mode\":\"random\"}");
        when(channelKeyCodec.decode(channel)).thenReturn("key-a\nkey-b");

        boolean changed = service.disableSelectedKey(channel, "key-b", "invalid key");

        assertThat(changed).isTrue();
        assertThat(channel.getChannelInfo()).contains("multi_key_disabled_reason").contains("invalid key");
        assertThat(service.hasEnabledKey(channel)).isTrue();
    }

    @Test
    void manageShouldReturnFilteredKeyStatusWithMaskedKeys() {
        ChannelEntity channel = channel("{\"is_multi_key\":true,\"multi_key_status_list\":{\"1\":2,\"2\":3},"
                + "\"multi_key_disabled_reason\":{\"2\":\"quota exhausted\"}}");
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("first-key\nsecond-key\nthird-key");

        ChannelMultiKeyManageResult result = service.manage(1, "get_key_status", null, 1, 20,
                ChannelConstants.STATUS_AUTO_DISABLED);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getStatusPage().getTotal()).isEqualTo(1);
        ChannelMultiKeyStatusItem item = result.getStatusPage().getKeys().getFirst();
        assertThat(item.getIndex()).isEqualTo(2);
        assertThat(item.getStatus()).isEqualTo(ChannelConstants.STATUS_AUTO_DISABLED);
        assertThat(item.getReason()).isEqualTo("quota exhausted");
        assertThat(item.getKeyPreview()).isEqualTo("third-key");
        assertThat(result.getStatusPage().getEnabledCount()).isEqualTo(1);
        assertThat(result.getStatusPage().getManualDisabledCount()).isEqualTo(1);
        assertThat(result.getStatusPage().getAutoDisabledCount()).isEqualTo(1);
    }

    @Test
    void manageShouldPersistManualDisableAndRefreshRoutingCache() {
        ChannelEntity channel = channel("{\"is_multi_key\":true,\"multi_key_size\":2}");
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("first-key\nsecond-key");

        ChannelMultiKeyManageResult result = service.manage(1, "disable_key", 1, null, null, null);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getMessage()).isEqualTo("密钥已禁用");
        assertThat(channel.getChannelInfo()).contains("\"1\":2");
        verify(channelRepository).updateChannelInfo(eq(1), anyString());
        verify(channelCacheRefreshService).refresh();
    }

    private ChannelEntity channel(String channelInfo) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1);
        channel.setChannelInfo(channelInfo);
        return channel;
    }
}
