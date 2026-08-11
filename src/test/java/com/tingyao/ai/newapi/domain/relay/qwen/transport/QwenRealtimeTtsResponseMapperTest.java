package com.tingyao.ai.newapi.domain.relay.qwen.transport;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import org.junit.jupiter.api.Test;

class QwenRealtimeTtsResponseMapperTest {

    private final QwenRealtimeTtsResponseMapper responseMapper = new QwenRealtimeTtsResponseMapper(new ObjectMapper());

    @Test
    void shouldMapPcmDeltaAndTerminalAudioUsage() {
        RealtimeTtsAudioListener listener = mock(RealtimeTtsAudioListener.class);

        responseMapper.map("{\"type\":\"response.audio.delta\",\"delta\":\"AQID\"}", listener);
        responseMapper.map("{\"type\":\"response.done\",\"response\":{\"usage\":{"
                + "\"output_tokens_details\":{\"audio_tokens\":75}}}}", listener);

        verify(listener).onAudioChunk(new byte[] {1, 2, 3});
        verify(listener).onOutputAudioTokensReported(75);
    }

    @Test
    void shouldIgnoreTerminalUsageWithoutAudioTokens() {
        RealtimeTtsAudioListener listener = mock(RealtimeTtsAudioListener.class);

        responseMapper.map("{\"type\":\"response.done\",\"response\":{\"usage\":{}}}", listener);

        verify(listener, org.mockito.Mockito.never()).onOutputAudioTokensReported(org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void shouldRejectInvalidUpstreamEvent() {
        RealtimeTtsAudioListener listener = mock(RealtimeTtsAudioListener.class);

        assertThatThrownBy(() -> responseMapper.map("{\"type\":\"response.audio.delta\",\"delta\":\"%%%\"}", listener))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Qwen realtime TTS upstream response is invalid");
        verify(listener, org.mockito.Mockito.never()).onAudioChunk(any());
    }
}
