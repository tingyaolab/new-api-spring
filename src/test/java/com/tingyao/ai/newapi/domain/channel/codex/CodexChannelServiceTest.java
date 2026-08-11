package com.tingyao.ai.newapi.domain.channel.codex;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.codex.enums.CodexWhamOperation;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexChannelResult;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexWhamResponse;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import java.io.ByteArrayInputStream;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CodexChannelServiceTest {

    private ChannelRepository channelRepository;
    private ChannelKeyCodec channelKeyCodec;
    private ChannelDefaultBaseUrlResolver baseUrlResolver;
    private ChannelCacheRefreshService channelCacheRefreshService;
    private CodexWhamRemoteClient whamRemoteClient;
    private SsrfProtectedRemoteContentClient remoteContentClient;
    private CodexChannelService service;

    @BeforeEach
    void setUp() {
        channelRepository = mock(ChannelRepository.class);
        channelKeyCodec = mock(ChannelKeyCodec.class);
        baseUrlResolver = mock(ChannelDefaultBaseUrlResolver.class);
        channelCacheRefreshService = mock(ChannelCacheRefreshService.class);
        whamRemoteClient = mock(CodexWhamRemoteClient.class);
        remoteContentClient = mock(SsrfProtectedRemoteContentClient.class);
        service = new CodexChannelService(channelRepository, channelKeyCodec, baseUrlResolver,
                channelCacheRefreshService, whamRemoteClient, remoteContentClient, new ObjectMapper());
    }

    @Test
    void rejectsMultiKeyChannelBeforeCallingCodex() {
        ChannelEntity channel = channel(7, "{\"is_multi_key\":true}");
        when(channelRepository.findById(7)).thenReturn(Optional.of(channel));

        CodexChannelResult result = service.manageUsage(7, CodexWhamOperation.USAGE);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo("channel.codex_multi_key_unsupported");
        verify(channelKeyCodec, org.mockito.Mockito.never()).decode(channel);
    }

    @Test
    void refreshesCredentialAfterUnauthorizedUsageAndRetriesOnce() throws Exception {
        ChannelEntity channel = channel(7, "");
        String initialCredential = "{\"access_token\":\"old-token\",\"refresh_token\":\"refresh-token\",\"account_id\":\"account-1\"}";
        when(channelRepository.findById(7)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn(initialCredential);
        when(baseUrlResolver.resolve(null, 57)).thenReturn("https://chatgpt.example.com");
        when(whamRemoteClient.execute(eq("https://chatgpt.example.com"), eq(""), any(), eq(CodexWhamOperation.USAGE)))
                .thenReturn(new CodexWhamResponse(401, "expired"),
                        new CodexWhamResponse(200, new ObjectMapper().readTree("{\"email\":\"user@example.com\"}")));
        RemoteContentResponse refreshResponse = mock(RemoteContentResponse.class);
        when(refreshResponse.getStatusCode()).thenReturn(200);
        when(refreshResponse.getBody()).thenReturn(new ByteArrayInputStream(
                "{\"access_token\":\"new-token\",\"refresh_token\":\"new-refresh\",\"expires_in\":3600}"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        when(remoteContentClient.post(eq("https://auth.openai.com/oauth/token"), any(), any(), eq(""), any()))
                .thenReturn(refreshResponse);

        CodexChannelResult result = service.manageUsage(7, CodexWhamOperation.USAGE);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getUpstreamStatus()).isEqualTo(200);
        verify(whamRemoteClient, times(2)).execute(eq("https://chatgpt.example.com"), eq(""), any(),
                eq(CodexWhamOperation.USAGE));
        verify(channelKeyCodec).replace(eq(channel), org.mockito.ArgumentMatchers.contains("new-token"));
        verify(channelRepository).updateKey(channel);
        verify(channelCacheRefreshService).refresh();
    }

    @Test
    void returnsUpstreamPayloadWithoutConvertingIt() throws Exception {
        ChannelEntity channel = channel(8, "");
        when(channelRepository.findById(8)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("{\"access_token\":\"token\",\"account_id\":\"account\"}");
        when(baseUrlResolver.resolve(null, 57)).thenReturn("https://chatgpt.example.com");
        Object payload = new ObjectMapper().readTree("{\"rate_limit\":{\"limit\":100}} ");
        when(whamRemoteClient.execute(eq("https://chatgpt.example.com"), eq(""), any(),
                eq(CodexWhamOperation.RESET_CREDITS))).thenReturn(new CodexWhamResponse(429, payload));

        CodexChannelResult result = service.manageUsage(8, CodexWhamOperation.RESET_CREDITS);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getUpstreamStatus()).isEqualTo(429);
        assertThat(result.getData()).isSameAs(payload);
    }

    private ChannelEntity channel(int id, String channelInfo) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(id);
        channel.setType(57);
        channel.setChannelInfo(channelInfo);
        return channel;
    }
}
