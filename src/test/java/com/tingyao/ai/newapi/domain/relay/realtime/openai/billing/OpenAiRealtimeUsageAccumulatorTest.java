package com.tingyao.ai.newapi.domain.relay.realtime.openai.billing;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.OpenAiRealtimeUsage;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class OpenAiRealtimeUsageAccumulatorTest {

    private final OpenAiRealtimeUsageAccumulator accumulator =
            new OpenAiRealtimeUsageAccumulator(new ObjectMapper());

    @Test
    void shouldFallbackToLocalUsageWhenResponseObjectIsMissing() {
        accumulator.recordClientEvent("{\"type\":\"session.update\",\"session\":{\"instructions\":\"12345678\"}}");
        accumulator.recordUpstreamEvent("{\"type\":\"response.output_audio_transcript.delta\",\"delta\":\"abcd\"}");

        OpenAiRealtimeUsage usage = accumulator.recordUpstreamEvent("{\"type\":\"response.done\"}");

        assertThat(usage.getInputTextTokens()).isEqualTo(2);
        assertThat(usage.getOutputTextTokens()).isEqualTo(1);
        assertThat(usage.getTotalTokens()).isEqualTo(3);
    }

    @Test
    void shouldPreferGaUpstreamUsageAndClearLocalEstimate() {
        accumulator.recordClientEvent("{\"type\":\"session.update\",\"session\":{\"instructions\":\"local estimate\"}}");
        String responseDone = String.join("",
                "{\"type\":\"response.done\",\"response\":{\"usage\":{",
                "\"input_tokens\":20,\"output_tokens\":10,",
                "\"input_token_details\":{\"text_tokens\":12,\"audio_tokens\":8},",
                "\"output_token_details\":{\"text_tokens\":4,\"audio_tokens\":6}}}}");

        OpenAiRealtimeUsage usage = accumulator.recordUpstreamEvent(responseDone);

        assertThat(usage.getInputTextTokens()).isEqualTo(12);
        assertThat(usage.getInputAudioTokens()).isEqualTo(8);
        assertThat(usage.getOutputTextTokens()).isEqualTo(4);
        assertThat(usage.getOutputAudioTokens()).isEqualTo(6);
        assertThat(accumulator.drainPendingUsage().getTotalTokens()).isZero();
    }

    @Test
    void shouldEstimateGaOutputAudioDeltaWithGoFormula() {
        String audio = Base64.getEncoder().encodeToString(new byte[48_000]);
        accumulator.recordUpstreamEvent("{\"type\":\"response.output_audio.delta\",\"delta\":\"" + audio + "\"}");

        OpenAiRealtimeUsage usage = accumulator.recordUpstreamEvent("{\"type\":\"response.done\"}");

        assertThat(usage.getOutputAudioTokens()).isEqualTo(13);
    }
}
