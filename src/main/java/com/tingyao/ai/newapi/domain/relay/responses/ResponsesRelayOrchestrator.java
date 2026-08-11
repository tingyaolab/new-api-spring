package com.tingyao.ai.newapi.domain.relay.responses;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesRelayRequest;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import org.springframework.stereotype.Service;

/** 复用统一中继编排，为 Responses 提供非流式和流式入口。 */
@Service
public class ResponsesRelayOrchestrator {

    private final RelayOrchestrator relayOrchestrator;
    private final ResponsesRelayAdapter responsesRelayAdapter;

    public ResponsesRelayOrchestrator(RelayOrchestrator relayOrchestrator, ResponsesRelayAdapter responsesRelayAdapter) {
        this.relayOrchestrator = relayOrchestrator;
        this.responsesRelayAdapter = responsesRelayAdapter;
    }

    public RelayHttpResponse relay(TokenContext tokenContext, ValidatedResponsesRelayRequest request) {
        return relayOrchestrator.relayChatCompletion(tokenContext, request.toRelayContextRequest(),
                context -> responsesRelayAdapter.invoke(context, request));
    }

    public RelayStreamHttpResponse relayStream(TokenContext tokenContext, ValidatedResponsesRelayRequest request) {
        return relayOrchestrator.relayStreamChatCompletion(tokenContext, request.toRelayContextRequest(),
                context -> responsesRelayAdapter.openStream(context, request), responsesRelayAdapter.createStreamLineProcessor());
    }
}
