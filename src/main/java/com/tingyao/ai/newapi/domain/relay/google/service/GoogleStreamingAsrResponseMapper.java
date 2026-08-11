package com.tingyao.ai.newapi.domain.relay.google.service;

import com.google.cloud.speech.v2.StreamingRecognizeResponse;
import com.google.cloud.speech.v2.StreamingRecognitionResult;
import com.google.protobuf.Duration;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventType;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** 将 Google Speech v2 响应转换为厂商无关的实时转写事件。 */
@Component
public class GoogleStreamingAsrResponseMapper {

    public List<RealtimeAsrEvent> map(StreamingRecognizeResponse response) {
        List<RealtimeAsrEvent> events = new ArrayList<>();
        if (response == null) {
            return events;
        }
        appendVoiceActivityEvent(response, events);
        for (StreamingRecognitionResult result : response.getResultsList()) {
            appendTranscriptEvent(result, events);
        }
        return events;
    }

    private void appendVoiceActivityEvent(StreamingRecognizeResponse response, List<RealtimeAsrEvent> events) {
        StreamingRecognizeResponse.SpeechEventType speechEventType = response.getSpeechEventType();
        if (StreamingRecognizeResponse.SpeechEventType.SPEECH_ACTIVITY_BEGIN.equals(speechEventType)) {
            events.add(new RealtimeAsrEvent(RealtimeAsrEventType.SPEECH_STARTED, null,
                    toMillis(response.getSpeechEventOffset())));
        }
        if (StreamingRecognizeResponse.SpeechEventType.SPEECH_ACTIVITY_END.equals(speechEventType)) {
            events.add(new RealtimeAsrEvent(RealtimeAsrEventType.SPEECH_STOPPED, null,
                    toMillis(response.getSpeechEventOffset())));
        }
    }

    private void appendTranscriptEvent(StreamingRecognitionResult result, List<RealtimeAsrEvent> events) {
        if (result.getAlternativesCount() == 0) {
            return;
        }
        String transcript = result.getAlternatives(0).getTranscript();
        if (transcript == null || transcript.isBlank()) {
            return;
        }
        RealtimeAsrEventType eventType = result.getIsFinal()
                ? RealtimeAsrEventType.TRANSCRIPT_FINAL : RealtimeAsrEventType.TRANSCRIPT_PARTIAL;
        events.add(new RealtimeAsrEvent(eventType, transcript, toMillis(result.getResultEndOffset())));
    }

    private long toMillis(Duration duration) {
        return duration.getSeconds() * 1_000L + duration.getNanos() / 1_000_000L;
    }
}
