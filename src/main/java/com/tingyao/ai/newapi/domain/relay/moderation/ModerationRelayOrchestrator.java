package com.tingyao.ai.newapi.domain.relay.moderation;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.moderation.model.ValidatedModerationRelayRequest;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import org.springframework.stereotype.Service;

/** Moderations 固定非流式，复用统一选路、结算与失败治理。 */
@Service
public class ModerationRelayOrchestrator {

    private final RelayOrchestrator relayOrchestrator;
    private final ModerationRelayAdapter moderationRelayAdapter;

    public ModerationRelayOrchestrator(RelayOrchestrator relayOrchestrator,
                                       ModerationRelayAdapter moderationRelayAdapter) {
        this.relayOrchestrator = relayOrchestrator;
        this.moderationRelayAdapter = moderationRelayAdapter;
    }

    public RelayHttpResponse relay(TokenContext tokenContext, ValidatedModerationRelayRequest request) {
        return relayOrchestrator.relayChatCompletion(tokenContext, request.toRelayContextRequest(),
                relayContext -> moderationRelayAdapter.invoke(relayContext, request));
    }
}
