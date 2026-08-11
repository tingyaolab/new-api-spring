package com.tingyao.ai.newapi.domain.relay.qwen.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventType;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** 将 Qwen-ASR 原生事件转换为统一实时转写事件。 */
@Component
public class QwenRealtimeAsrResponseMapper {

    public List<RealtimeAsrEvent> map(JsonNode response) {
        List<RealtimeAsrEvent> events = new ArrayList<>();
        String type = text(response, "type");
        if ("input_audio_buffer.speech_started".equals(type)) {
            events.add(new RealtimeAsrEvent(RealtimeAsrEventType.SPEECH_STARTED, null,
                    response.path("audio_start_ms").asLong()));
        } else if ("input_audio_buffer.speech_stopped".equals(type)) {
            events.add(new RealtimeAsrEvent(RealtimeAsrEventType.SPEECH_STOPPED, null,
                    response.path("audio_end_ms").asLong()));
        } else if ("conversation.item.input_audio_transcription.text".equals(type)) {
            String text = text(response, "text");
            String stash = text(response, "stash");
            String transcript = (text == null ? "" : text) + (stash == null ? "" : stash);
            if (!transcript.isBlank()) {
                events.add(new RealtimeAsrEvent(RealtimeAsrEventType.TRANSCRIPT_PARTIAL, transcript, null));
            }
        } else if ("conversation.item.input_audio_transcription.completed".equals(type)) {
            String transcript = text(response, "transcript");
            if (transcript != null && !transcript.isBlank()) {
                events.add(new RealtimeAsrEvent(RealtimeAsrEventType.TRANSCRIPT_FINAL, transcript, null));
            }
        } else if ("error".equals(type) || "conversation.item.input_audio_transcription.failed".equals(type)) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Qwen realtime ASR upstream returned an error");
        }
        return events;
    }

    public boolean isCompleted(JsonNode response) {
        return "session.finished".equals(text(response, "type"));
    }

    private String text(JsonNode node, String fieldName) {
        JsonNode value = node == null ? null : node.get(fieldName);
        return value == null || value.isNull() ? null : value.asText();
    }
}
