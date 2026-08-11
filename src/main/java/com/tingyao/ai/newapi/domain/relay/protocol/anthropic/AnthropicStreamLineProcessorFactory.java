package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/** 为每次 Claude SSE 请求创建独立的用量聚合器。 */
@Component
public class AnthropicStreamLineProcessorFactory {

    private final ObjectMapper objectMapper;

    public AnthropicStreamLineProcessorFactory(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public AnthropicStreamLineProcessor create() {
        return new AnthropicStreamLineProcessor(objectMapper);
    }
}
