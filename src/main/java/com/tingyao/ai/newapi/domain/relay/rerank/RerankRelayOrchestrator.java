package com.tingyao.ai.newapi.domain.relay.rerank;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.rerank.model.ValidatedRerankRelayRequest;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import org.springframework.stereotype.Service;

/** Rerank 固定非流式，复用统一选路、结算与失败治理。 */
@Service
public class RerankRelayOrchestrator {

    private final RelayOrchestrator relayOrchestrator;
    private final RerankRelayAdapter rerankRelayAdapter;

    public RerankRelayOrchestrator(RelayOrchestrator relayOrchestrator, RerankRelayAdapter rerankRelayAdapter) {
        this.relayOrchestrator = relayOrchestrator;
        this.rerankRelayAdapter = rerankRelayAdapter;
    }

    public RelayHttpResponse relay(TokenContext tokenContext, ValidatedRerankRelayRequest request) {
        return relayOrchestrator.relayChatCompletion(tokenContext, request.toRelayContextRequest(),
                relayContext -> rerankRelayAdapter.invoke(relayContext, request));
    }
}
