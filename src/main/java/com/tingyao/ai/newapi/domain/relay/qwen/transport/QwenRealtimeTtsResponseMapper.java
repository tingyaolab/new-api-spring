package com.tingyao.ai.newapi.domain.relay.qwen.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import java.util.Base64;
import org.springframework.stereotype.Component;

/** 映射 Qwen-TTS-Realtime 上游事件为统一的音频与实际用量回调。 */
@Component
public class QwenRealtimeTtsResponseMapper {

    private final ObjectMapper objectMapper;

    public QwenRealtimeTtsResponseMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void map(String payload, RealtimeTtsAudioListener listener) {
        try {
            JsonNode response = objectMapper.readTree(payload);
            String type = response.path("type").asText();
            if ("response.audio.delta".equals(type)) {
                mapAudioDelta(response, listener);
            } else if ("response.done".equals(type)) {
                mapOutputAudioTokens(response, listener);
            } else if ("error".equals(type)) {
                throw new BusinessException(ErrorCode.BAD_GATEWAY, "Qwen realtime TTS upstream returned an error");
            }
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Qwen realtime TTS upstream response is invalid");
        }
    }

    private void mapAudioDelta(JsonNode response, RealtimeTtsAudioListener listener) {
        String delta = response.path("delta").asText();
        if (delta.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Qwen realtime TTS audio delta is invalid");
        }
        listener.onAudioChunk(Base64.getDecoder().decode(delta));
    }

    private void mapOutputAudioTokens(JsonNode response, RealtimeTtsAudioListener listener) {
        JsonNode audioTokens = response.path("response").path("usage")
                .path("output_tokens_details").path("audio_tokens");
        if (audioTokens.canConvertToInt() && audioTokens.intValue() >= 0) {
            listener.onOutputAudioTokensReported(audioTokens.intValue());
        }
    }
}
