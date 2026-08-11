package com.tingyao.ai.newapi.domain.relay.responses;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesCompactionRequest;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import org.springframework.stereotype.Service;

/** Compact 固定非流式，复用统一的选路、结算与失败治理。 */
@Service
public class ResponsesCompactionRelayOrchestrator {

    private final RelayOrchestrator relayOrchestrator;
    private final ResponsesCompactionRelayAdapter responsesCompactionRelayAdapter;

    public ResponsesCompactionRelayOrchestrator(RelayOrchestrator relayOrchestrator,
                                                ResponsesCompactionRelayAdapter responsesCompactionRelayAdapter) {
        this.relayOrchestrator = relayOrchestrator;
        this.responsesCompactionRelayAdapter = responsesCompactionRelayAdapter;
    }

    public RelayHttpResponse relay(TokenContext tokenContext, ValidatedResponsesCompactionRequest request) {
        return relayOrchestrator.relayChatCompletion(tokenContext, request.toRelayContextRequest(),
                relayContext -> responsesCompactionRelayAdapter.invoke(relayContext, request));
    }
}
