package com.tingyao.ai.newapi.domain.channel.google.realtime.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiCredentials;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoogleStreamingAsrChannelConfigResolverTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ChannelKeyCodec channelKeyCodec = mock(ChannelKeyCodec.class);
    private final VertexAiAccessTokenService accessTokenService = mock(VertexAiAccessTokenService.class);
    private final GoogleStreamingAsrChannelConfigResolver resolver = new GoogleStreamingAsrChannelConfigResolver(
            objectMapper, channelKeyCodec, accessTokenService);

    @Test
    void shouldResolveDefaultRecognizerAndRuntimeCallConfig() {
        ChannelEntity channel = channelWithSettings("{\"google_streaming_stt\":{\"enabled\":true,\"language_code\":\"zh-CN\"}}");
        when(channelKeyCodec.decode(channel)).thenReturn("service-account-json");
        when(accessTokenService.getAccessToken(eq(1001), eq("service-account-json")))
                .thenReturn(serviceAccountToken("project-a", "access-token"));

        GoogleStreamingAsrChannelConfig config = resolver.resolve(channel, 16000, true);

        assertThat(config.getGrpcCallConfig().getEndpoint()).isEqualTo("speech.googleapis.com:443");
        assertThat(config.getGrpcCallConfig().getAccessToken()).isEqualTo("access-token");
        assertThat(config.getGrpcCallConfig().getDeadlineSeconds()).isEqualTo(300);
        assertThat(config.getStartRequest().getRecognizer())
                .isEqualTo("projects/project-a/locations/global/recognizers/_");
        assertThat(config.getStartRequest().getModel()).isEqualTo("latest_long");
        assertThat(config.getStartRequest().getLanguageCode()).isEqualTo("zh-CN");
        assertThat(config.getStartRequest().getSampleRateHertz()).isEqualTo(16000);
        assertThat(config.getStartRequest().isInterimResults()).isTrue();
        assertThat(config.getStartRequest().isVoiceActivityEventsEnabled()).isTrue();
        assertThat(config.getStartRequest().getSpeechBeginTimeoutMillis()).isNull();
        assertThat(config.getStartRequest().getSpeechEndTimeoutMillis()).isNull();
    }

    @Test
    void shouldRejectMultiKeyChannelBeforeReadingCredentials() {
        ChannelEntity channel = channelWithSettings("{\"google_streaming_stt\":{\"enabled\":true}}");
        channel.setChannelInfo("{\"is_multi_key\":true}");

        assertThatThrownBy(() -> resolver.resolve(channel, 16000, false))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Google streaming STT does not support multi-key channels");
    }

    @Test
    void shouldRejectInvalidDeadlineAndNotRequestAccessToken() {
        ChannelEntity channel = channelWithSettings(
                "{\"google_streaming_stt\":{\"enabled\":true,\"deadline_seconds\":301}}");

        assertThatThrownBy(() -> resolver.resolve(channel, 16000, false))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Google streaming STT deadline is invalid");
    }

    @Test
    void shouldRejectVoiceActivityTimeoutWhenEventsAreDisabled() {
        ChannelEntity channel = channelWithSettings("""
                {"google_streaming_stt":{"enabled":true,"voice_activity_events_enabled":false,
                "speech_end_timeout_ms":1500}}
                """);

        assertThatThrownBy(() -> resolver.resolve(channel, 16000, false))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Google streaming STT voice activity timeout requires voice activity events");
    }

    private ChannelEntity channelWithSettings(String settings) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1001);
        channel.setSettings(settings);
        return channel;
    }

    private VertexAiServiceAccountToken serviceAccountToken(String projectId, String accessToken) {
        VertexAiCredentials credentials = new VertexAiCredentials();
        credentials.setProjectId(projectId);
        credentials.setClientEmail("google@example.iam.gserviceaccount.com");
        credentials.setPrivateKey("private-key");
        return new VertexAiServiceAccountToken(credentials, accessToken);
    }
}
