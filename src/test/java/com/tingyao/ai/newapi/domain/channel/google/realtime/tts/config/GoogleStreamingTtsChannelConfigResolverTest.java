package com.tingyao.ai.newapi.domain.channel.google.realtime.tts.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiCredentials;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;

class GoogleStreamingTtsChannelConfigResolverTest {

    private final ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
    private final VertexAiAccessTokenService accessTokenService = mock(VertexAiAccessTokenService.class);
    private final GoogleStreamingTtsChannelConfigResolver resolver = new GoogleStreamingTtsChannelConfigResolver(
            new ObjectMapper(), channelKeyCodec, accessTokenService);

    @Test
    void shouldResolveDefaultTtsCallConfig() {
        ChannelEntity channel = channel("{\"google_streaming_tts\":{\"enabled\":true,\"language_code\":\"zh-CN\"}}");
        when(channelKeyCodec.decode(channel)).thenReturn("service-account-json");
        when(accessTokenService.getAccessToken(eq(1001), eq("service-account-json")))
                .thenReturn(serviceAccountToken("access-token"));

        GoogleStreamingTtsChannelConfig config = resolver.resolve(channel);

        assertThat(config.getGrpcCallConfig().getEndpoint()).isEqualTo("texttospeech.googleapis.com:443");
        assertThat(config.getStartRequest().getLanguageCode()).isEqualTo("zh-CN");
        assertThat(config.getStartRequest().getVoiceName()).isEqualTo("en-US-Chirp3-HD-Charon");
        assertThat(config.getStartRequest().getSampleRateHertz()).isEqualTo(24_000);
        assertThat(config.getStartRequest().getSpeakingRate()).isEqualTo(1.0);
    }

    @Test
    void shouldRejectNonVertexChannel() {
        ChannelEntity channel = channel("{\"google_streaming_tts\":{\"enabled\":true}}");
        channel.setType(17);

        assertThatThrownBy(() -> resolver.resolve(channel))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Google streaming TTS requires a Vertex AI channel");
    }

    @Test
    void shouldRejectMultiKeyChannel() {
        ChannelEntity channel = channel("{\"google_streaming_tts\":{\"enabled\":true}}");
        channel.setChannelInfo("{\"is_multi_key\":true}");

        assertThatThrownBy(() -> resolver.resolve(channel))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Google streaming TTS does not support multi-key channels");
    }

    private ChannelEntity channel(String settings) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1001);
        channel.setType(41);
        channel.setSettings(settings);
        return channel;
    }

    private VertexAiServiceAccountToken serviceAccountToken(String accessToken) {
        VertexAiCredentials credentials = new VertexAiCredentials();
        credentials.setProjectId("project-a");
        credentials.setClientEmail("google@example.iam.gserviceaccount.com");
        credentials.setPrivateKey("private-key");
        return new VertexAiServiceAccountToken(credentials, accessToken);
    }
}
