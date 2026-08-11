package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToAnthropicUsageConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AnthropicMessagesStreamLineProcessorTest {

    @Test
    void selectsNativeAnthropicProcessorWhenPayloadContainsType() {
        ObjectMapper objectMapper = new ObjectMapper();
        AnthropicMessagesStreamLineProcessor processor = new AnthropicMessagesStreamLineProcessor(
                objectMapper,
                new AnthropicStreamLineProcessorFactory(objectMapper),
                new OpenAiChatToAnthropicUsageConverter(objectMapper),
                new RelayOutputTokenEstimator(),
                new GeminiUsageMapper()
        );

        RelayStreamProcessedLine processedLine = processor.process(
                "data: {\"type\":\"message_start\",\"message\":{\"usage\":{\"input_tokens\":12}}}"
        );

        assertThat(processedLine.getResponseContent()).startsWith("event: message_start\ndata: ");
        assertThat(processedLine.getUsageSnapshot().getPromptTokens()).isEqualTo(12);
        assertThat(processor.finish().getResponseContent()).isNull();
    }
}
