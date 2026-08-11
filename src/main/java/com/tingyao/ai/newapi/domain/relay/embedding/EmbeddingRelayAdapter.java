package com.tingyao.ai.newapi.domain.relay.embedding;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.channel.gemini.GeminiNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.embedding.model.ValidatedEmbeddingRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

/** 按渠道类型选择 Embeddings 协议转换与上游调用。 */
@Service
public class EmbeddingRelayAdapter {

    private final OpenAiCompatibleAdapter openAiCompatibleAdapter;
    private final GeminiNativeAdapter geminiNativeAdapter;
    private final GeminiEmbeddingRequestConverter geminiEmbeddingRequestConverter;

    public EmbeddingRelayAdapter(OpenAiCompatibleAdapter openAiCompatibleAdapter,
                                 GeminiNativeAdapter geminiNativeAdapter,
                                 GeminiEmbeddingRequestConverter geminiEmbeddingRequestConverter) {
        this.openAiCompatibleAdapter = openAiCompatibleAdapter;
        this.geminiNativeAdapter = geminiNativeAdapter;
        this.geminiEmbeddingRequestConverter = geminiEmbeddingRequestConverter;
    }

    public RelayHttpResponse invoke(RelayContext relayContext, ValidatedEmbeddingRelayRequest validatedRequest) {
        Integer channelType = relayContext.getSelectedChannel().getType();
        if (Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(channelType)) {
            return openAiCompatibleAdapter.invoke(relayContext, validatedRequest.getRootNode());
        }
        if (Integer.valueOf(ChannelConstants.TYPE_GEMINI).equals(channelType)) {
            return geminiNativeAdapter.invokeBatchEmbedContents(
                    relayContext,
                    geminiEmbeddingRequestConverter.convert(relayContext, validatedRequest)
            );
        }
        throw new I18nBusinessException(ErrorCode.NOT_IMPLEMENTED, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }
}
