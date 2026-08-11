package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GeminiToAnthropicStreamLineProcessorTest {

    @Test
    void convertsGeminiChunksToClaudeEventsAndKeepsGeminiUsage() {
        GeminiToAnthropicStreamLineProcessor processor = processor();

        RelayStreamProcessedLine first = processor.process("data: {\"candidates\":[{\"index\":0,\"content\":{\"parts\":[{\"text\":\"Hello\"}]}}]}");
        RelayStreamProcessedLine started = processor.process("data: {\"candidates\":[{\"index\":0,\"content\":{\"parts\":[{\"text\":\"world\"}]},\"finishReason\":\"STOP\"}],\"usageMetadata\":{\"promptTokenCount\":10,\"toolUsePromptTokenCount\":2,\"candidatesTokenCount\":3,\"thoughtsTokenCount\":1,\"cachedContentTokenCount\":2,\"totalTokenCount\":16,\"promptTokensDetails\":[{\"modality\":\"IMAGE\",\"tokenCount\":2}],\"toolUsePromptTokensDetails\":[{\"modality\":\"AUDIO\",\"tokenCount\":3}],\"candidatesTokensDetails\":[{\"modality\":\"IMAGE\",\"tokenCount\":1},{\"modality\":\"AUDIO\",\"tokenCount\":2}]}}");
        RelayStreamProcessedLine completed = processor.finish();

        assertThat(first.getResponseContent()).isNull();
        assertThat(started.getResponseContent()).contains("event: message_start");
        assertThat(started.getResponseContent()).contains("Hello");
        assertThat(completed.getResponseContent()).contains("world");
        assertThat(completed.getResponseContent()).contains("event: message_delta");
        assertThat(completed.getResponseContent()).contains("\"input_tokens\":12");
        assertThat(completed.getResponseContent()).contains("\"output_tokens\":4");
        assertThat(completed.getUsageSnapshot().getPromptTokens()).isEqualTo(12);
        assertThat(completed.getUsageSnapshot().getCompletionTokens()).isEqualTo(4);
        assertThat(completed.getUsageSnapshot().getCachedTokens()).isEqualTo(2);
        assertThat(completed.getUsageSnapshot().getImageTokens()).isEqualTo(2);
        assertThat(completed.getUsageSnapshot().getAudioTokens()).isEqualTo(3);
        assertThat(completed.getUsageSnapshot().getOutputImageTokens()).isEqualTo(1);
        assertThat(completed.getUsageSnapshot().getCompletionAudioTokens()).isEqualTo(2);
        assertThat(completed.getUsageSnapshot().getUsageSemantic()).isEqualTo("gemini");
    }

    @Test
    void patchesZeroGeminiCompletionUsageWhenTextWasGenerated() {
        GeminiToAnthropicStreamLineProcessor processor = processor();

        processor.process("data: {\"candidates\":[{\"index\":0,\"content\":{\"parts\":[{\"text\":\"hello\"}]}}]}");
        processor.process("data: {\"candidates\":[{\"index\":0,\"content\":{\"parts\":[]},\"finishReason\":\"STOP\"}],\"usageMetadata\":{\"promptTokenCount\":5,\"totalTokenCount\":5}}");
        RelayStreamProcessedLine completed = processor.finish();

        assertThat(completed.getUsageSnapshot().getPromptTokens()).isEqualTo(5);
        assertThat(completed.getUsageSnapshot().getCompletionTokens()).isEqualTo(2);
        assertThat(completed.getUsageSnapshot().getTotalTokens()).isEqualTo(7);
        assertThat(completed.getResponseContent()).contains("\"output_tokens\":2");
    }

    @Test
    void estimatesImageOutputWhenGeminiDoesNotReturnUsageMetadata() {
        GeminiToAnthropicStreamLineProcessor processor = processor();

        processor.process("data: {\"candidates\":[{\"index\":0,\"content\":{\"parts\":[{\"inlineData\":{\"mimeType\":\"image/png\",\"data\":\"aGVsbG8=\"}}]}}]}");
        RelayStreamProcessedLine completed = processor.finish();

        assertThat(completed.getUsageSnapshot().getCompletionTokens()).isEqualTo(1400);
        assertThat(completed.getResponseContent()).contains("![image](data:image/png;base64,aGVsbG8=)");
    }

    @Test
    void convertsThoughtAndFunctionCallToClaudeBlocks() {
        GeminiToAnthropicStreamLineProcessor processor = processor();

        processor.process("data: {\"candidates\":[{\"index\":0,\"content\":{\"parts\":[{\"thought\":true,\"text\":\"I need weather\"}]}}]}");
        RelayStreamProcessedLine thinking = processor.process("data: {\"candidates\":[{\"index\":0,\"content\":{\"parts\":[{\"functionCall\":{\"name\":\"weather\",\"args\":{\"city\":\"Beijing\"}}}]}}]}");
        RelayStreamProcessedLine completed = processor.finish();

        assertThat(thinking.getResponseContent()).contains("thinking_delta");
        assertThat(thinking.getResponseContent()).contains("I need weather");
        assertThat(completed.getResponseContent()).contains("\"type\":\"tool_use\"");
        assertThat(completed.getResponseContent()).contains("\"name\":\"weather\"");
        assertThat(completed.getResponseContent()).contains("input_json_delta");
        assertThat(completed.getResponseContent()).contains("\"stop_reason\":\"tool_use\"");
    }

    private GeminiToAnthropicStreamLineProcessor processor() {
        ObjectMapper objectMapper = new ObjectMapper();
        GeminiToAnthropicStreamLineProcessor processor = new GeminiToAnthropicStreamLineProcessor(
                objectMapper,
                new OpenAiChatToAnthropicUsageConverter(objectMapper),
                new RelayOutputTokenEstimator(),
                new GeminiUsageMapper()
        );
        RelayContext relayContext = mock(RelayContext.class);
        when(relayContext.getUpstreamModel()).thenReturn("gemini-2.5-pro");
        processor.initialize(relayContext);
        return processor;
    }
}
