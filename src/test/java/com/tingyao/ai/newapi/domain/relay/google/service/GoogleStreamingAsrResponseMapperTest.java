package com.tingyao.ai.newapi.domain.relay.google.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.cloud.speech.v2.SpeechRecognitionAlternative;
import com.google.cloud.speech.v2.StreamingRecognizeResponse;
import com.google.cloud.speech.v2.StreamingRecognitionResult;
import com.google.protobuf.Duration;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventType;
import java.util.List;
import org.junit.jupiter.api.Test;

class GoogleStreamingAsrResponseMapperTest {

    private final GoogleStreamingAsrResponseMapper mapper = new GoogleStreamingAsrResponseMapper();

    @Test
    void shouldMapVoiceActivityAndTranscriptEvents() {
        StreamingRecognizeResponse response = StreamingRecognizeResponse.newBuilder()
                .setSpeechEventType(StreamingRecognizeResponse.SpeechEventType.SPEECH_ACTIVITY_BEGIN)
                .setSpeechEventOffset(Duration.newBuilder().setSeconds(2).setNanos(300_000_000).build())
                .addResults(result(false, "partial transcript", 2_500))
                .addResults(result(true, "final transcript", 3_000))
                .build();

        List<RealtimeAsrEvent> events = mapper.map(response);

        assertThat(events).extracting(RealtimeAsrEvent::getType).containsExactly(
                RealtimeAsrEventType.SPEECH_STARTED,
                RealtimeAsrEventType.TRANSCRIPT_PARTIAL,
                RealtimeAsrEventType.TRANSCRIPT_FINAL);
        assertThat(events.get(0).getOffsetMillis()).isEqualTo(2_300);
        assertThat(events.get(1).getTranscript()).isEqualTo("partial transcript");
        assertThat(events.get(2).getTranscript()).isEqualTo("final transcript");
        assertThat(events.get(2).getOffsetMillis()).isEqualTo(3_000);
    }

    @Test
    void shouldIgnoreBlankAndUnsupportedEvents() {
        StreamingRecognizeResponse response = StreamingRecognizeResponse.newBuilder()
                .setSpeechEventType(StreamingRecognizeResponse.SpeechEventType.END_OF_SINGLE_UTTERANCE)
                .addResults(result(true, " ", 1_000))
                .build();

        assertThat(mapper.map(response)).isEmpty();
    }

    private StreamingRecognitionResult result(boolean finalResult, String transcript, long offsetMillis) {
        return StreamingRecognitionResult.newBuilder()
                .setIsFinal(finalResult)
                .setResultEndOffset(Duration.newBuilder()
                        .setSeconds(offsetMillis / 1_000)
                        .setNanos((int) (offsetMillis % 1_000) * 1_000_000)
                        .build())
                .addAlternatives(SpeechRecognitionAlternative.newBuilder().setTranscript(transcript).build())
                .build();
    }
}
