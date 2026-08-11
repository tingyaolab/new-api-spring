package com.tingyao.ai.newapi.domain.relay.rerank;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.rerank.model.ValidatedRerankRelayRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

/** 当前仅支持 OpenAI-compatible 渠道的 Rerank 透传。 */
@Service
public class RerankRelayAdapter {

    private final OpenAiCompatibleAdapter openAiCompatibleAdapter;

    public RerankRelayAdapter(OpenAiCompatibleAdapter openAiCompatibleAdapter) {
        this.openAiCompatibleAdapter = openAiCompatibleAdapter;
    }

    public RelayHttpResponse invoke(RelayContext relayContext, ValidatedRerankRelayRequest request) {
        if (relayContext.getSelectedChannel().getType() != ChannelConstants.TYPE_OPENAI) {
            throw new I18nBusinessException(ErrorCode.NOT_IMPLEMENTED, I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
        return openAiCompatibleAdapter.invoke(relayContext, request.getRootNode());
    }
}
