package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToAnthropicUsageConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamLineProcessor;
import org.springframework.stereotype.Component;

/** 为 Claude Messages 流入口创建一次性协议识别与转换状态机。 */
@Component
public class AnthropicMessagesStreamLineProcessorFactory {

    private final ObjectMapper objectMapper;
    private final AnthropicStreamLineProcessorFactory anthropicStreamLineProcessorFactory;
    private final OpenAiChatToAnthropicUsageConverter usageConverter;
    private final RelayOutputTokenEstimator outputTokenEstimator;
    private final GeminiUsageMapper geminiUsageMapper;

    public AnthropicMessagesStreamLineProcessorFactory(ObjectMapper objectMapper,
                                                        AnthropicStreamLineProcessorFactory anthropicStreamLineProcessorFactory,
                                                        OpenAiChatToAnthropicUsageConverter usageConverter,
                                                        RelayOutputTokenEstimator outputTokenEstimator,
                                                        GeminiUsageMapper geminiUsageMapper) {
        this.objectMapper = objectMapper;
        this.anthropicStreamLineProcessorFactory = anthropicStreamLineProcessorFactory;
        this.usageConverter = usageConverter;
        this.outputTokenEstimator = outputTokenEstimator;
        this.geminiUsageMapper = geminiUsageMapper;
    }

    public RelayStreamLineProcessor create() {
        return new AnthropicMessagesStreamLineProcessor(
                objectMapper, anthropicStreamLineProcessorFactory, usageConverter,
                outputTokenEstimator, geminiUsageMapper);
    }
}
