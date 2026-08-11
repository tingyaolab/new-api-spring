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
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayNonStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.AnthropicToOpenAiChatRequestConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.GeminiToOpenAiChatResponseConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToGeminiRequestConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToAnthropicResponseConverter;
import org.springframework.stereotype.Service;

/** 按选中渠道为 Claude Messages 请求选择原生或 OpenAI Chat 协议。 */
@Service
public class AnthropicMessagesRelayAdapter implements RelayNonStreamUpstreamClient {

    private final AnthropicNativeAdapter anthropicNativeAdapter;
    private final VertexClaudeNativeAdapter vertexClaudeNativeAdapter;
    private final OpenAiCompatibleAdapter openAiCompatibleAdapter;
    private final GeminiNativeAdapter geminiNativeAdapter;
    private final AnthropicToOpenAiChatRequestConverter requestConverter;
    private final OpenAiChatToGeminiRequestConverter openAiChatToGeminiRequestConverter;
    private final GeminiToOpenAiChatResponseConverter geminiToOpenAiChatResponseConverter;
    private final OpenAiChatToAnthropicResponseConverter responseConverter;

    public AnthropicMessagesRelayAdapter(AnthropicNativeAdapter anthropicNativeAdapter,
                                         VertexClaudeNativeAdapter vertexClaudeNativeAdapter,
                                         OpenAiCompatibleAdapter openAiCompatibleAdapter,
                                         GeminiNativeAdapter geminiNativeAdapter,
                                         AnthropicToOpenAiChatRequestConverter requestConverter,
                                         OpenAiChatToGeminiRequestConverter openAiChatToGeminiRequestConverter,
                                         GeminiToOpenAiChatResponseConverter geminiToOpenAiChatResponseConverter,
                                         OpenAiChatToAnthropicResponseConverter responseConverter) {
        this.anthropicNativeAdapter = anthropicNativeAdapter;
        this.vertexClaudeNativeAdapter = vertexClaudeNativeAdapter;
        this.openAiCompatibleAdapter = openAiCompatibleAdapter;
        this.geminiNativeAdapter = geminiNativeAdapter;
        this.requestConverter = requestConverter;
        this.openAiChatToGeminiRequestConverter = openAiChatToGeminiRequestConverter;
        this.geminiToOpenAiChatResponseConverter = geminiToOpenAiChatResponseConverter;
        this.responseConverter = responseConverter;
    }

    @Override
    public RelayHttpResponse invoke(RelayContext relayContext) {
        Integer channelType = resolveChannelType(relayContext);
        if (Integer.valueOf(ChannelConstants.TYPE_ANTHROPIC).equals(channelType)) {
            return anthropicNativeAdapter.invoke(relayContext);
        }
        if (Integer.valueOf(ChannelConstants.TYPE_VERTEX_AI).equals(channelType)) {
            return vertexClaudeNativeAdapter.invoke(relayContext);
        }
        if (Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(channelType)) {
            return invokeOpenAiChat(relayContext);
        }
        if (Integer.valueOf(ChannelConstants.TYPE_GEMINI).equals(channelType)) {
            return invokeGeminiGenerateContent(relayContext);
        }
        throw new BusinessException(ErrorCode.NOT_IMPLEMENTED,
                "Anthropic Messages only supports Anthropic, OpenAI, Gemini, and Vertex AI channels");
    }

    private RelayHttpResponse invokeOpenAiChat(RelayContext relayContext) {
        ObjectNode openAiRequest = requestConverter.convert(relayContext);
        RelayHttpResponse upstreamResponse = openAiCompatibleAdapter.invoke(relayContext, openAiRequest);
        if (!isSuccessfulStatus(upstreamResponse.getStatusCode().value())) {
            return upstreamResponse;
        }
        // 仅转换成功响应，错误负载仍由既有渠道错误链路处理。
        return responseConverter.convert(upstreamResponse);
    }

    private RelayHttpResponse invokeGeminiGenerateContent(RelayContext relayContext) {
        ObjectNode openAiRequest = requestConverter.convert(relayContext);
        ObjectNode geminiRequest = openAiChatToGeminiRequestConverter.convert(relayContext, openAiRequest);
        RelayHttpResponse upstreamResponse = geminiNativeAdapter.invokeGenerateContent(relayContext, geminiRequest);
        if (!isSuccessfulStatus(upstreamResponse.getStatusCode().value())) {
            return upstreamResponse;
        }
        RelayHttpResponse openAiResponse = geminiToOpenAiChatResponseConverter.convert(relayContext, upstreamResponse);
        return responseConverter.convert(openAiResponse);
    }

    private Integer resolveChannelType(RelayContext relayContext) {
        if (relayContext == null || relayContext.getSelectedChannel() == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Relay channel is unavailable");
        }
        return relayContext.getSelectedChannel().getType();
    }

    private boolean isSuccessfulStatus(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }
}
