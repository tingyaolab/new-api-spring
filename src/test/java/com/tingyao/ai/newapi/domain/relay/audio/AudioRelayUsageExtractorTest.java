package com.tingyao.ai.newapi.domain.relay.audio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import static org.assertj.core.api.Assertions.assertThat;

class AudioRelayUsageExtractorTest {

    private final AudioRelayUsageExtractor extractor = new AudioRelayUsageExtractor(new ObjectMapper());

    @Test
    void extractReadsInputAndOutputUsage() {
        AudioRelayUsageSnapshot snapshot = extractor.extract(response("""
                {"text":"ok","usage":{"input_tokens":100,"output_tokens":20,"total_tokens":120}}
                """));

        assertThat(snapshot.getInputTextTokens()).isEqualTo(100);
        assertThat(snapshot.getOutputTextTokens()).isEqualTo(20);
        assertThat(snapshot.getTotalTokens()).isEqualTo(120);
    }

    @Test
    void extractReadsAudioDetails() {
        AudioRelayUsageSnapshot snapshot = extractor.extract(response("""
                {"usage":{"input_tokens":120,"output_tokens":50,"input_tokens_details":{"text_tokens":100,"audio_tokens":20},"output_tokens_details":{"text_tokens":30,"audio_tokens":20}}}
                """));

        assertThat(snapshot.getInputTextTokens()).isEqualTo(100);
        assertThat(snapshot.getInputAudioTokens()).isEqualTo(20);
        assertThat(snapshot.getOutputTextTokens()).isEqualTo(30);
        assertThat(snapshot.getOutputAudioTokens()).isEqualTo(20);
        assertThat(snapshot.getTotalTokens()).isEqualTo(170);
    }

    private RelayHttpResponse response(String body) {
        return new RelayHttpResponse(HttpStatus.OK, HttpHeaders.EMPTY, body, null);
    }
}
