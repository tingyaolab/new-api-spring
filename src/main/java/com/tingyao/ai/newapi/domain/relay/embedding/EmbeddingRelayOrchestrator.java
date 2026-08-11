package com.tingyao.ai.newapi.domain.relay.embedding;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.embedding.model.ValidatedEmbeddingRelayRequest;
import com.tingyao.ai.newapi.domain.relay.service.RelayOrchestrator;
import org.springframework.stereotype.Service;

/** 复用 Relay 非流式编排，提供 Embeddings 专属的协议适配入口。 */
@Service
public class EmbeddingRelayOrchestrator {

    private final RelayOrchestrator relayOrchestrator;
    private final EmbeddingRelayAdapter embeddingRelayAdapter;

    public EmbeddingRelayOrchestrator(RelayOrchestrator relayOrchestrator,
                                      EmbeddingRelayAdapter embeddingRelayAdapter) {
        this.relayOrchestrator = relayOrchestrator;
        this.embeddingRelayAdapter = embeddingRelayAdapter;
    }

    public RelayHttpResponse relayEmbedding(TokenContext tokenContext,
                                            ValidatedEmbeddingRelayRequest validatedRequest) {
        return relayOrchestrator.relayChatCompletion(
                tokenContext,
                validatedRequest.toRelayContextRequest(),
                relayContext -> embeddingRelayAdapter.invoke(relayContext, validatedRequest)
        );
    }
}
