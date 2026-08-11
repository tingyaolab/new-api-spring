package com.tingyao.ai.newapi.domain.relay.qwen.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventType;
import java.util.List;
import org.junit.jupiter.api.Test;

class QwenRealtimeAsrResponseMapperTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final QwenRealtimeAsrResponseMapper mapper = new QwenRealtimeAsrResponseMapper();

    @Test
    void shouldMapVadAndRealtimeText() throws Exception {
        List<RealtimeAsrEvent> speechStarted = mapper.map(objectMapper.readTree("""
                {"type":"input_audio_buffer.speech_started","audio_start_ms":120}
                """));
        List<RealtimeAsrEvent> partial = mapper.map(objectMapper.readTree("""
                {"type":"conversation.item.input_audio_transcription.text","text":"北京","stash":"欢迎你"}
                """));
        List<RealtimeAsrEvent> completed = mapper.map(objectMapper.readTree("""
                {"type":"conversation.item.input_audio_transcription.completed","transcript":"北京欢迎你"}
                """));

        assertThat(speechStarted.getFirst().getType()).isEqualTo(RealtimeAsrEventType.SPEECH_STARTED);
        assertThat(speechStarted.getFirst().getOffsetMillis()).isEqualTo(120L);
        assertThat(partial.getFirst().getType()).isEqualTo(RealtimeAsrEventType.TRANSCRIPT_PARTIAL);
        assertThat(partial.getFirst().getTranscript()).isEqualTo("北京欢迎你");
        assertThat(completed.getFirst().getType()).isEqualTo(RealtimeAsrEventType.TRANSCRIPT_FINAL);
    }
}
