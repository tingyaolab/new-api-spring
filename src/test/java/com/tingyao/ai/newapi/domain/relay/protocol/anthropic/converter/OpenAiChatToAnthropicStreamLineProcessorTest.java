package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenAiChatToAnthropicStreamLineProcessorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void buffersOpenAiChunksAndEmitsClaudeCompletionAtStreamEnd() {
        OpenAiChatToAnthropicStreamLineProcessor processor = processor();

        RelayStreamProcessedLine first = processor.process("data: {\"id\":\"chat_1\",\"model\":\"gpt-4o\","
                + "\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}");
        RelayStreamProcessedLine start = processor.process("data: {\"id\":\"chat_1\",\"model\":\"gpt-4o\","
                + "\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}");
        RelayStreamProcessedLine text = processor.process("data: {\"id\":\"chat_1\",\"model\":\"gpt-4o\","
                + "\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}],"
                + "\"usage\":{\"prompt_tokens\":100,\"completion_tokens\":2,\"total_tokens\":102}}");
        RelayStreamProcessedLine done = processor.process("data: [DONE]");
        RelayStreamProcessedLine completion = processor.finish();

        assertThat(first.getResponseContent()).isNull();
        assertThat(start.getResponseContent()).contains("event: message_start");
        assertThat(start.getResponseContent()).contains("\"input_tokens\":12");
        assertThat(text.getResponseContent()).contains("event: content_block_start");
        assertThat(text.getResponseContent()).contains("\"text\":\"Hello\"");
        assertThat(done.getResponseContent()).isNull();
        assertThat(completion.getResponseContent()).contains("event: content_block_stop");
        assertThat(completion.getResponseContent()).contains("event: message_delta");
        assertThat(completion.getResponseContent()).contains("event: message_stop");
        assertThat(completion.getUsageSnapshot().getPromptTokens()).isEqualTo(100);
        assertThat(completion.getUsageSnapshot().getCompletionTokens()).isEqualTo(2);
    }

    @Test
    void closesEveryParallelToolBlockBeforeMessageStop() {
        OpenAiChatToAnthropicStreamLineProcessor processor = processor();

        processor.process("data: {\"id\":\"chat_2\",\"model\":\"gpt-4o\","
                + "\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}");
        processor.process("data: {\"id\":\"chat_2\",\"model\":\"gpt-4o\",\"choices\":[{\"delta\":{"
                + "\"tool_calls\":[{\"index\":0,\"id\":\"call_0\",\"function\":{\"name\":\"weather\",\"arguments\":\"{\\\"city\\\":\"}},"
                + "{\"index\":1,\"id\":\"call_1\",\"function\":{\"name\":\"time\",\"arguments\":\"{}\"}}]}}]}");
        RelayStreamProcessedLine toolCalls = processor.process("data: {\"id\":\"chat_2\",\"model\":\"gpt-4o\",\"choices\":[],"
                + "\"usage\":{\"prompt_tokens\":20,\"completion_tokens\":3}}");
        RelayStreamProcessedLine completion = processor.finish();

        assertThat(toolCalls.getResponseContent()).contains("\"index\":0");
        assertThat(toolCalls.getResponseContent()).contains("\"index\":1");
        assertThat(toolCalls.getResponseContent()).contains("input_json_delta");
        assertThat(completion.getResponseContent()).contains("content_block_stop");
        assertThat(completion.getResponseContent()).contains("\"index\":0");
        assertThat(completion.getResponseContent()).contains("\"index\":1");
        assertThat(completion.getResponseContent()).contains("\"stop_reason\":\"end_turn\"");
    }

    @Test
    void keepsFinalContentWhenFinishReasonAndUsageArriveInSeparateChunks() {
        OpenAiChatToAnthropicStreamLineProcessor processor = processor();

        processor.process("data: {\"id\":\"chat_3\",\"model\":\"gpt-4o\","
                + "\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}");
        processor.process("data: {\"id\":\"chat_3\",\"model\":\"gpt-4o\","
                + "\"choices\":[{\"delta\":{\"content\":\"truncated\"},\"finish_reason\":\"length\"}]}");
        RelayStreamProcessedLine text = processor.process("data: {\"id\":\"chat_3\",\"model\":\"gpt-4o\","
                + "\"choices\":[],\"usage\":{\"prompt_tokens\":8,\"completion_tokens\":3,\"total_tokens\":11}}");
        RelayStreamProcessedLine completion = processor.finish();

        assertThat(text.getResponseContent()).contains("truncated");
        assertThat(completion.getResponseContent()).contains("\"stop_reason\":\"max_tokens\"");
        assertThat(completion.getUsageSnapshot().getCompletionTokens()).isEqualTo(3);
    }

    private OpenAiChatToAnthropicStreamLineProcessor processor() {
        OpenAiChatToAnthropicStreamLineProcessor processor = new OpenAiChatToAnthropicStreamLineProcessor(
                objectMapper, new OpenAiChatToAnthropicUsageConverter(objectMapper));
        processor.setEstimatedPromptTokens(12);
        return processor;
    }
}
