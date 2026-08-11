package com.tingyao.ai.newapi.domain.channel.balance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelRuntimeGovernanceService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChannelBalanceServiceTest {

    private ChannelRepository channelRepository;
    private ChannelKeyCodec channelKeyCodec;
    private ChannelDefaultBaseUrlResolver baseUrlResolver;
    private ChannelBalanceRemoteClient remoteClient;
    private ChannelRuntimeGovernanceService runtimeGovernanceService;
    private OptionService optionService;
    private ObjectMapper objectMapper;
    private ChannelBalanceService service;

    @BeforeEach
    void setUp() {
        channelRepository = mock(ChannelRepository.class);
        channelKeyCodec = mock(ChannelKeyCodec.class);
        baseUrlResolver = mock(ChannelDefaultBaseUrlResolver.class);
        remoteClient = mock(ChannelBalanceRemoteClient.class);
        runtimeGovernanceService = mock(ChannelRuntimeGovernanceService.class);
        optionService = mock(OptionService.class);
        objectMapper = new ObjectMapper();
        service = new ChannelBalanceService(channelRepository, channelKeyCodec, baseUrlResolver, remoteClient,
                runtimeGovernanceService, optionService, objectMapper);
    }

    @Test
    void refreshChannelCalculatesOpenAiBalanceAndPersistsIt() throws Exception {
        ChannelEntity channel = channel(7, 1);
        when(channelRepository.findById(7)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("secret");
        when(baseUrlResolver.resolve(null, 1)).thenReturn("https://api.example.com");
        when(remoteClient.getJson(eq("https://api.example.com/v1/dashboard/billing/subscription"), org.mockito.ArgumentMatchers.any()))
                .thenReturn(objectMapper.readTree("{\"hard_limit_usd\":20,\"has_payment_method\":true}"));
        when(remoteClient.getJson(org.mockito.ArgumentMatchers.startsWith("https://api.example.com/v1/dashboard/billing/usage?"),
                org.mockito.ArgumentMatchers.any())).thenReturn(objectMapper.readTree("{\"total_usage\":250}"));

        ChannelBalanceResult result = service.refreshChannel(7);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getBalance()).isEqualByComparingTo("17.5");
        verify(channelRepository).updateBalance(eq(7),
                org.mockito.ArgumentMatchers.argThat(value -> value.compareTo(new BigDecimal("17.5")) == 0), anyLong());
    }

    @Test
    void refreshChannelUsesDeepSeekCnyBalance() throws Exception {
        ChannelEntity channel = channel(8, 43);
        when(channelRepository.findById(8)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("secret");
        when(remoteClient.getJson(eq("https://api.deepseek.com/user/balance"), org.mockito.ArgumentMatchers.any()))
                .thenReturn(objectMapper.readTree("{\"balance_infos\":[{\"currency\":\"USD\",\"total_balance\":\"1\"},{\"currency\":\"CNY\",\"total_balance\":\"8.5\"}]}"));

        ChannelBalanceResult result = service.refreshChannel(8);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getBalance()).isEqualByComparingTo("8.5");
    }

    @Test
    void refreshChannelRejectsMultiKeyChannelsBeforeRemoteCall() throws Exception {
        ChannelEntity channel = channel(9, 1);
        channel.setChannelInfo("{\"is_multi_key\":true}");
        when(channelRepository.findById(9)).thenReturn(Optional.of(channel));

        ChannelBalanceResult result = service.refreshChannel(9);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo("channel.balance_multi_key_unsupported");
        verify(channelKeyCodec, never()).decode(channel);
        verify(remoteClient, never()).getJson(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void refreshAllChannelsSkipsFailuresAndDisablesExhaustedChannels() throws Exception {
        ChannelEntity exhaustedChannel = channel(10, 43);
        ChannelEntity unsupportedChannel = channel(11, 3);
        when(channelRepository.listEnabledChannels()).thenReturn(List.of(exhaustedChannel, unsupportedChannel));
        when(channelKeyCodec.decode(exhaustedChannel)).thenReturn("secret");
        when(channelKeyCodec.decode(unsupportedChannel)).thenReturn("secret");
        when(remoteClient.getJson(eq("https://api.deepseek.com/user/balance"), org.mockito.ArgumentMatchers.any()))
                .thenReturn(objectMapper.readTree("{\"balance_infos\":[{\"currency\":\"CNY\",\"total_balance\":\"0\"}]}"));

        service.refreshAllChannels();

        verify(runtimeGovernanceService).disableForInsufficientBalance(exhaustedChannel);
        verify(channelRepository, never()).updateBalance(eq(11), org.mockito.ArgumentMatchers.any(), anyLong());
    }

    private ChannelEntity channel(int id, int type) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(id);
        channel.setType(type);
        channel.setName("test-channel");
        return channel;
    }
}
