package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.channel.anthropic.AnthropicNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.gemini.GeminiNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.vertex.VertexClaudeNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.AnthropicToOpenAiChatRequestConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToGeminiRequestConverter;
import org.springframework.stereotype.Service;

/** 按渠道类型建立 Claude Messages 的原生或 OpenAI Chat SSE 上游连接。 */
@Service
public class AnthropicMessagesStreamAdapter implements RelayStreamUpstreamClient {

    private final AnthropicNativeAdapter anthropicNativeAdapter;
    private final VertexClaudeNativeAdapter vertexClaudeNativeAdapter;
    private final OpenAiCompatibleAdapter openAiCompatibleAdapter;
    private final GeminiNativeAdapter geminiNativeAdapter;
    private final AnthropicToOpenAiChatRequestConverter requestConverter;
    private final OpenAiChatToGeminiRequestConverter openAiChatToGeminiRequestConverter;

    public AnthropicMessagesStreamAdapter(AnthropicNativeAdapter anthropicNativeAdapter,
                                          VertexClaudeNativeAdapter vertexClaudeNativeAdapter,
                                          OpenAiCompatibleAdapter openAiCompatibleAdapter,
                                          GeminiNativeAdapter geminiNativeAdapter,
                                          AnthropicToOpenAiChatRequestConverter requestConverter,
                                          OpenAiChatToGeminiRequestConverter openAiChatToGeminiRequestConverter) {
        this.anthropicNativeAdapter = anthropicNativeAdapter;
        this.vertexClaudeNativeAdapter = vertexClaudeNativeAdapter;
        this.openAiCompatibleAdapter = openAiCompatibleAdapter;
        this.geminiNativeAdapter = geminiNativeAdapter;
        this.requestConverter = requestConverter;
        this.openAiChatToGeminiRequestConverter = openAiChatToGeminiRequestConverter;
    }

    @Override
    public RelayStreamUpstreamResponse openStream(RelayContext relayContext) {
        Integer channelType = resolveChannelType(relayContext);
        if (Integer.valueOf(ChannelConstants.TYPE_ANTHROPIC).equals(channelType)) {
            return anthropicNativeAdapter.openStream(relayContext);
        }
        if (Integer.valueOf(ChannelConstants.TYPE_VERTEX_AI).equals(channelType)) {
            return vertexClaudeNativeAdapter.openStream(relayContext);
        }
        if (Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(channelType)) {
            ObjectNode openAiRequest = requestConverter.convert(relayContext);
            return openAiCompatibleAdapter.openStream(relayContext, openAiRequest);
        }
        if (Integer.valueOf(ChannelConstants.TYPE_GEMINI).equals(channelType)) {
            ObjectNode openAiRequest = requestConverter.convert(relayContext);
            ObjectNode geminiRequest = openAiChatToGeminiRequestConverter.convert(relayContext, openAiRequest);
            return geminiNativeAdapter.openGenerateContentStream(relayContext, geminiRequest);
        }
        throw new BusinessException(ErrorCode.NOT_IMPLEMENTED,
                "Anthropic Messages stream only supports Anthropic, OpenAI, Gemini, and Vertex AI channels");
    }

    private Integer resolveChannelType(RelayContext relayContext) {
        if (relayContext == null || relayContext.getSelectedChannel() == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Relay channel is unavailable");
        }
        return relayContext.getSelectedChannel().getType();
    }
}
