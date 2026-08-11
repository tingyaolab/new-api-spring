package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RelayFallbackUsageEstimatorTest {

    private final RelayOutputTokenEstimator outputTokenEstimator = new RelayOutputTokenEstimator();
    private final RelayFallbackUsageEstimator fallbackUsageEstimator = new RelayFallbackUsageEstimator(
            new ObjectMapper(),
            outputTokenEstimator
    );

    @Test
    void resolveNonStreamEstimatesChatContentReasoningAndToolCalls() {
        String responseBody = """
                {"choices":[{"message":{"content":"answer","reasoning_content":"thinking",
                "tool_calls":[{"function":{"name":"lookup","arguments":"{\\\"q\\\":1}"}}]}}]}
                """;

        RelayUsageSnapshot usageSnapshot = fallbackUsageEstimator.resolveNonStream(
                "gpt-4o", responseBody, 80, null);

        int expectedCompletionTokens = outputTokenEstimator.estimateByModel(
                "gpt-4o", "answerthinkinglookup{\"q\":1}");
        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(80);
        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(expectedCompletionTokens);
        assertThat(usageSnapshot.getTotalTokens()).isEqualTo(80 + expectedCompletionTokens);
    }

    @Test
    void resolveNonStreamEstimatesResponsesOutputText() {
        String responseBody = """
                {"output":[{"type":"message","content":[{"type":"output_text","text":"response text"}]}]}
                """;

        RelayUsageSnapshot usageSnapshot = fallbackUsageEstimator.resolveNonStream(
                "gpt-4o", responseBody, 25, null);

        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(25);
        assertThat(usageSnapshot.getCompletionTokens())
                .isEqualTo(outputTokenEstimator.estimateByModel("gpt-4o", "response text"));
    }

    @Test
    void resolveNonStreamCompletesMissingPromptAndPreservesUsageDetails() {
        RelayUsageSnapshot upstreamUsage = new RelayUsageSnapshot(
                0, 5, 5, 2, 3, 1, 2, 4, 6, 7, 8, "responses", new BigDecimal("0.01"));

        RelayUsageSnapshot usageSnapshot = fallbackUsageEstimator.resolveNonStream(
                "gpt-4o", "{}", 40, upstreamUsage);

        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(40);
        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(5);
        assertThat(usageSnapshot.getTotalTokens()).isEqualTo(45);
        assertThat(usageSnapshot.getCachedTokens()).isEqualTo(2);
        assertThat(usageSnapshot.getOutputImageTokens()).isEqualTo(6);
        assertThat(usageSnapshot.getCost()).isEqualByComparingTo("0.01");
    }

    @Test
    void resolveNonStreamKeepsEstimatedPromptWhenResponseCannotBeParsed() {
        RelayUsageSnapshot usageSnapshot = fallbackUsageEstimator.resolveNonStream(
                "gpt-4o", "not-json", 32, null);

        assertThat(usageSnapshot.getPromptTokens()).isEqualTo(32);
        assertThat(usageSnapshot.getCompletionTokens()).isZero();
        assertThat(usageSnapshot.getTotalTokens()).isEqualTo(32);
    }

    @Test
    void resolveNonStreamEstimatesPureGeminiImageOutput() {
        String responseBody = """
                {"candidates":[{"content":{"parts":[
                  {"inlineData":{"mimeType":"image/png","data":"aGVsbG8="}},
                  {"inlineData":{"mimeType":"image/jpeg","data":"d29ybGQ="}}
                ]}}]}
                """;

        RelayUsageSnapshot usageSnapshot = fallbackUsageEstimator.resolveNonStream(
                "gemini-image", responseBody, 20, new RelayUsageSnapshot(20, 0, 20));

        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(2800);
        assertThat(usageSnapshot.getTotalTokens()).isEqualTo(2820);
    }

    @Test
    void resolveNonStreamDoesNotCountGeminiAudioAsImage() {
        String responseBody = """
                {"candidates":[{"content":{"parts":[
                  {"inlineData":{"mimeType":"audio/mpeg","data":"aGVsbG8="}}
                ]}}]}
                """;

        RelayUsageSnapshot usageSnapshot = fallbackUsageEstimator.resolveNonStream(
                "gemini-audio", responseBody, 20, null);

        assertThat(usageSnapshot.getCompletionTokens()).isZero();
        assertThat(usageSnapshot.getTotalTokens()).isEqualTo(20);
    }

    @Test
    void resolveNonStreamKeepsUpstreamCompletionForGeminiImageOutput() {
        String responseBody = """
                {"candidates":[{"content":{"parts":[
                  {"inlineData":{"mimeType":"image/png","data":"aGVsbG8="}}
                ]}}]}
                """;

        RelayUsageSnapshot usageSnapshot = fallbackUsageEstimator.resolveNonStream(
                "gemini-image", responseBody, 20, new RelayUsageSnapshot(20, 700, 720));

        assertThat(usageSnapshot.getCompletionTokens()).isEqualTo(700);
        assertThat(usageSnapshot.getTotalTokens()).isEqualTo(720);
    }

    @Test
    void extractStreamOutputReadsSupportedProtocolDeltas() {
        assertThat(fallbackUsageEstimator.extractStreamOutput(
                "data: {\"choices\":[{\"delta\":{\"content\":\"answer\",\"reasoning_content\":\"think\","
                        + "\"tool_calls\":[{\"function\":{\"name\":\"lookup\",\"arguments\":\"{}\"}}]}}]}"))
                .isEqualTo("answerthinklookup{}");
        assertThat(fallbackUsageEstimator.extractStreamOutput(
                "data: {\"type\":\"response.output_text.delta\",\"delta\":\"response\"}"))
                .isEqualTo("response");
        assertThat(fallbackUsageEstimator.extractStreamOutput(
                "data: {\"type\":\"content_block_delta\",\"delta\":{\"text\":\"claude\"}}"))
                .isEqualTo("claude");
        assertThat(fallbackUsageEstimator.extractStreamOutput(
                "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"gemini\"}]}}]}"))
                .isEqualTo("gemini");
    }
}
