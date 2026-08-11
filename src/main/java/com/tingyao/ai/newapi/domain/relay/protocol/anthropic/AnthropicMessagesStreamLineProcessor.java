package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.GeminiToAnthropicStreamLineProcessor;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToAnthropicStreamLineProcessor;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToAnthropicUsageConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage.GeminiUsageMapper;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamContextAwareProcessor;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamLineProcessor;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;

/** 根据首个 data 负载识别原生 Anthropic 或 OpenAI Chat 上游流。 */
public class AnthropicMessagesStreamLineProcessor implements RelayStreamContextAwareProcessor {

    private final ObjectMapper objectMapper;
    private final AnthropicStreamLineProcessor nativeAnthropicProcessor;
    private final OpenAiChatToAnthropicStreamLineProcessor openAiProcessor;
    private final GeminiToAnthropicStreamLineProcessor geminiProcessor;
    private RelayStreamLineProcessor delegate;
    private Integer channelType;

    public AnthropicMessagesStreamLineProcessor(ObjectMapper objectMapper,
                                                AnthropicStreamLineProcessorFactory anthropicStreamLineProcessorFactory,
                                                OpenAiChatToAnthropicUsageConverter usageConverter,
                                                RelayOutputTokenEstimator outputTokenEstimator,
                                                GeminiUsageMapper geminiUsageMapper) {
        this.objectMapper = objectMapper;
        this.nativeAnthropicProcessor = (AnthropicStreamLineProcessor) anthropicStreamLineProcessorFactory.create();
        this.openAiProcessor = new OpenAiChatToAnthropicStreamLineProcessor(objectMapper, usageConverter);
        this.geminiProcessor = new GeminiToAnthropicStreamLineProcessor(
                objectMapper, usageConverter, outputTokenEstimator, geminiUsageMapper);
    }

    @Override
    public void initialize(RelayContext relayContext) {
        channelType = relayContext == null || relayContext.getSelectedChannel() == null
                ? null
                : relayContext.getSelectedChannel().getType();
        BillingSession billingSession = relayContext == null ? null : relayContext.getBillingSession();
        if (billingSession != null && billingSession.getSnapshot() != null) {
            // Go message_start 使用预扣阶段计算的提示词数，而非渠道返回的最终 usage。
            openAiProcessor.setEstimatedPromptTokens(billingSession.getSnapshot().getPromptTokens());
        }
        geminiProcessor.initialize(relayContext);
    }

    @Override
    public RelayStreamProcessedLine process(String upstreamLine) {
        if (delegate == null) {
            delegate = detectDelegate(upstreamLine);
            if (delegate == null) {
                return RelayStreamProcessedLine.suppress();
            }
        }
        return delegate.process(upstreamLine);
    }

    @Override
    public RelayStreamProcessedLine finish() {
        return delegate == null ? RelayStreamProcessedLine.suppress() : delegate.finish();
    }

    private RelayStreamLineProcessor detectDelegate(String upstreamLine) {
        if (Integer.valueOf(ChannelConstants.TYPE_GEMINI).equals(channelType)) {
            return geminiProcessor;
        }
        String payload = extractDataPayload(upstreamLine);
        if (payload == null || payload.isEmpty() || "[DONE]".equals(payload)) {
            return null;
        }
        try {
            JsonNode event = objectMapper.readTree(payload);
            if (event != null && event.path("type").isTextual()) {
                // Anthropic 每个有效负载都带 type，OpenAI Chat chunk 不带该字段。
                return nativeAnthropicProcessor;
            }
        } catch (Exception exception) {
            // 交由 OpenAI 转换器给出统一的 BAD_GATEWAY 错误。
        }
        return openAiProcessor;
    }

    private String extractDataPayload(String upstreamLine) {
        if (upstreamLine == null) {
            return null;
        }
        String trimmedLine = upstreamLine.trim();
        if (!trimmedLine.startsWith("data:")) {
            return null;
        }
        return trimmedLine.substring(5).trim();
    }
}
