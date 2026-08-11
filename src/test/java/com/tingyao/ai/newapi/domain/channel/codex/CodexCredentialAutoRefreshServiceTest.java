package com.tingyao.ai.newapi.domain.channel.codex;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CodexCredentialAutoRefreshServiceTest {

    private static final Instant NOW = Instant.parse("2026-08-02T00:00:00Z");

    @Test
    void refreshesCredentialExpiringWithinOneDayAndRefreshesCacheOnce() {
        ChannelRepository repository = mock(ChannelRepository.class);
        ChannelKeyCodec keyCodec = mock(ChannelKeyCodec.class);
        CodexChannelService channelService = mock(CodexChannelService.class);
        ChannelCacheRefreshService cacheRefreshService = mock(ChannelCacheRefreshService.class);
        ChannelEntity channel = channel(7);
        when(repository.listCodexCredentialRefreshCandidates(null, 200)).thenReturn(List.of(channel));
        when(keyCodec.decode(channel)).thenReturn(credentialJson("2026-08-02T12:00:00Z"));
        when(channelService.refreshCredentialForAutoRefresh(channel)).thenReturn(true);

        CodexCredentialAutoRefreshService service = new CodexCredentialAutoRefreshService(
                repository, keyCodec, channelService, cacheRefreshService,
                new ObjectMapper(), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(service.refreshExpiringCredentials()).isEqualTo(1);
        verify(channelService).refreshCredentialForAutoRefresh(channel);
        verify(cacheRefreshService).refresh();
    }

    @Test
    void skipsCredentialOutsideRefreshWindow() {
        ChannelRepository repository = mock(ChannelRepository.class);
        ChannelKeyCodec keyCodec = mock(ChannelKeyCodec.class);
        CodexChannelService channelService = mock(CodexChannelService.class);
        ChannelCacheRefreshService cacheRefreshService = mock(ChannelCacheRefreshService.class);
        ChannelEntity channel = channel(8);
        when(repository.listCodexCredentialRefreshCandidates(null, 200)).thenReturn(List.of(channel));
        when(keyCodec.decode(channel)).thenReturn(credentialJson("2026-08-04T00:00:01Z"));

        CodexCredentialAutoRefreshService service = new CodexCredentialAutoRefreshService(
                repository, keyCodec, channelService, cacheRefreshService,
                new ObjectMapper(), Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(service.refreshExpiringCredentials()).isZero();
        verify(channelService, never()).refreshCredentialForAutoRefresh(channel);
        verify(cacheRefreshService, never()).refresh();
    }

    private ChannelEntity channel(int id) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(id);
        channel.setType(57);
        channel.setName("codex-" + id);
        channel.setChannelInfo("{}");
        return channel;
    }

    private String credentialJson(String expired) {
        return "{\"access_token\":\"access\",\"refresh_token\":\"refresh\",\"expired\":\""
                + expired + "\"}";
    }
}
