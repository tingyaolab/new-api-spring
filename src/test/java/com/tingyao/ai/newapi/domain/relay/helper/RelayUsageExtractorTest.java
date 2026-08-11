package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RelayUsageExtractorTest {

    private final RelayUsageExtractor relayUsageExtractor = new RelayUsageExtractor(
            new ObjectMapper(), new GeminiUsageMapper());

    @Test
    void extractNonStreamUsageReadsGeminiUsageMetadata() {
        String responseBody = "{"
                + "\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"hello\"}]}}],"
                + "\"usageMetadata\":{"
                + "\"promptTokenCount\":10,"
                + "\"toolUsePromptTokenCount\":2,"
                + "\"candidatesTokenCount\":5,"
                + "\"thoughtsTokenCount\":3,"
                + "\"cachedContentTokenCount\":4,"
                + "\"totalTokenCount\":20"
                + "}"
                + "}";

        RelayUsageSnapshot usageSnapshot = relayUsageExtractor.extractNonStreamUsage(responseBody);

        assertThat(usageSnapshot).isNotNull();
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(12);
        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(8);
        assertThat(usageSnapshot.getTotalTokens()).isEqualTo(20);
        assertThat(usageSnapshot.getCachedTokens()).isEqualTo(4);
        assertThat(usageSnapshot.getUsageSemantic()).isEqualTo("gemini");
    }

    @Test
    void extractStreamUsageLineReadsGeminiUsageMetadata() {
        String sseLine = "data: {\"usageMetadata\":{"
                + "\"promptTokenCount\":6,"
                + "\"candidatesTokenCount\":1,"
                + "\"thoughtsTokenCount\":11,"
                + "\"totalTokenCount\":18"
                + "}}";

        RelayUsageSnapshot usageSnapshot = relayUsageExtractor.extractStreamUsageLine(sseLine);

        assertThat(usageSnapshot).isNotNull();
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(6);
        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(12);
        assertThat(usageSnapshot.getTotalTokens()).isEqualTo(18);
        assertThat(usageSnapshot.getUsageSemantic()).isEqualTo("gemini");
    }

    @Test
    void extractNonStreamUsageReadsGeminiMultimodalDetails() {
        RelayUsageSnapshot usageSnapshot = relayUsageExtractor.extractNonStreamUsage("""
                {"usageMetadata":{
                  "promptTokenCount":10,"toolUsePromptTokenCount":5,
                  "candidatesTokenCount":8,"thoughtsTokenCount":2,"totalTokenCount":25,
                  "promptTokensDetails":[
                    {"modality":"TEXT","tokenCount":6},
                    {"modality":"IMAGE","tokenCount":3},
                    {"modality":"AUDIO","tokenCount":1}],
                  "toolUsePromptTokensDetails":[
                    {"modality":"IMAGE","tokenCount":2},
                    {"modality":"AUDIO","tokenCount":3}],
                  "candidatesTokensDetails":[
                    {"modality":"TEXT","tokenCount":4},
                    {"modality":"IMAGE","tokenCount":4},
                    {"modality":"AUDIO","tokenCount":2}]}}
                """);

        assertThat(usageSnapshot).isNotNull();
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(15);
        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(10);
        assertThat(usageSnapshot.getImageTokens()).isEqualTo(5);
        assertThat(usageSnapshot.getAudioTokens()).isEqualTo(4);
        assertThat(usageSnapshot.getOutputImageTokens()).isEqualTo(4);
        assertThat(usageSnapshot.getCompletionAudioTokens()).isEqualTo(2);
    }

    @Test
    void extractNonStreamUsageReadsAnthropicCacheUsage() {
        RelayUsageSnapshot usageSnapshot = relayUsageExtractor.extractNonStreamUsage("""
                {"usage":{"input_tokens":10,"output_tokens":4,"cache_read_input_tokens":3,
                "cache_creation":{"ephemeral_5m_input_tokens":2,"ephemeral_1h_input_tokens":1}}}
                """);

        assertThat(usageSnapshot).isNotNull();
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(10);
        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(4);
        assertThat(usageSnapshot.getCachedTokens()).isEqualTo(3);
        assertThat(usageSnapshot.getCacheCreationTokens()).isEqualTo(3);
        assertThat(usageSnapshot.getCacheCreation5mTokens()).isEqualTo(2);
        assertThat(usageSnapshot.getCacheCreation1hTokens()).isEqualTo(1);
        assertThat(usageSnapshot.getUsageSemantic()).isEqualTo("anthropic");
    }

    @Test
    void extractNonStreamUsageReadsResponsesMultimodalDetails() {
        RelayUsageSnapshot usageSnapshot = relayUsageExtractor.extractNonStreamUsage("""
                {"usage":{"input_tokens":100,"output_tokens":40,"total_tokens":140,
                "input_tokens_details":{"cached_tokens":20,"cached_creation_tokens":3,
                "cache_write_tokens":5,"image_tokens":7,"audio_tokens":11},
                "output_tokens_details":{"image_tokens":13,"audio_tokens":17}}}
                """);

        assertThat(usageSnapshot).isNotNull();
        assertThat(usageSnapshot.getCachedTokens()).isEqualTo(20);
        assertThat(usageSnapshot.getCacheCreationTokens()).isEqualTo(5);
        assertThat(usageSnapshot.getImageTokens()).isEqualTo(7);
        assertThat(usageSnapshot.getOutputImageTokens()).isEqualTo(13);
        assertThat(usageSnapshot.getAudioTokens()).isEqualTo(11);
        assertThat(usageSnapshot.getCompletionAudioTokens()).isEqualTo(17);
        assertThat(usageSnapshot.getUsageSemantic()).isEqualTo("responses");
    }

    @Test
    void extractNonStreamUsageReadsOpenAiOutputImageTokens() {
        RelayUsageSnapshot usageSnapshot = relayUsageExtractor.extractNonStreamUsage("""
                {"usage":{"prompt_tokens":10,"completion_tokens":4,"total_tokens":14,
                "prompt_tokens_details":{"cached_creation_tokens":2,"cache_write_tokens":5},
                "completion_tokens_details":{"image_tokens":3}}}
                """);

        assertThat(usageSnapshot).isNotNull();
        assertThat(usageSnapshot.getCacheCreationTokens()).isEqualTo(5);
        assertThat(usageSnapshot.getOutputImageTokens()).isEqualTo(3);
    }
}
