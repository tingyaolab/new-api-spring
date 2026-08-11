package com.tingyao.ai.newapi.domain.relay.responses;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.channel.codex.CodexResponsesAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.gemini.GeminiNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesRelayRequest;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamLineProcessor;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

/** 按渠道类型分发 Responses 请求的协议转换与上游调用。 */
@Service
public class ResponsesRelayAdapter {

    private final OpenAiCompatibleAdapter openAiCompatibleAdapter;
    private final GeminiNativeAdapter geminiNativeAdapter;
    private final CodexResponsesAdapter codexResponsesAdapter;
    private final ResponsesToGeminiRequestConverter responsesToGeminiRequestConverter;
    private final GeminiResponsesResponseConverter geminiResponsesResponseConverter;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    public ResponsesRelayAdapter(OpenAiCompatibleAdapter openAiCompatibleAdapter, GeminiNativeAdapter geminiNativeAdapter,
                                 CodexResponsesAdapter codexResponsesAdapter,
                                 ResponsesToGeminiRequestConverter responsesToGeminiRequestConverter,
                                 GeminiResponsesResponseConverter geminiResponsesResponseConverter,
                                 com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        this.openAiCompatibleAdapter = openAiCompatibleAdapter;
        this.geminiNativeAdapter = geminiNativeAdapter;
        this.codexResponsesAdapter = codexResponsesAdapter;
        this.responsesToGeminiRequestConverter = responsesToGeminiRequestConverter;
        this.geminiResponsesResponseConverter = geminiResponsesResponseConverter;
        this.objectMapper = objectMapper;
    }

    public RelayHttpResponse invoke(RelayContext relayContext, ValidatedResponsesRelayRequest request) {
        int channelType = relayContext.getSelectedChannel().getType();
        if (channelType == ChannelConstants.TYPE_OPENAI) {
            return openAiCompatibleAdapter.invoke(relayContext, request.getRootNode());
        }
        if (channelType == ChannelConstants.TYPE_GEMINI) {
            RelayHttpResponse upstreamResponse = geminiNativeAdapter.invokeGenerateContent(relayContext,
                    responsesToGeminiRequestConverter.convert(relayContext, request));
            return geminiResponsesResponseConverter.convert(relayContext, upstreamResponse);
        }
        if (channelType == ChannelConstants.TYPE_CODEX) {
            return codexResponsesAdapter.invoke(relayContext, request.getRootNode());
        }
        throw new I18nBusinessException(ErrorCode.NOT_IMPLEMENTED, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }

    public RelayStreamUpstreamResponse openStream(RelayContext relayContext, ValidatedResponsesRelayRequest request) {
        int channelType = relayContext.getSelectedChannel().getType();
        if (channelType == ChannelConstants.TYPE_OPENAI) {
            return openAiCompatibleAdapter.openStream(relayContext, request.getRootNode());
        }
        if (channelType == ChannelConstants.TYPE_GEMINI) {
            return geminiNativeAdapter.openGenerateContentStream(relayContext,
                    responsesToGeminiRequestConverter.convert(relayContext, request));
        }
        if (channelType == ChannelConstants.TYPE_CODEX) {
            return codexResponsesAdapter.openStream(relayContext, request.getRootNode());
        }
        throw new I18nBusinessException(ErrorCode.NOT_IMPLEMENTED, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }

    public RelayStreamLineProcessor createStreamLineProcessor() {
        return new GeminiResponsesStreamLineProcessor(objectMapper);
    }
}
