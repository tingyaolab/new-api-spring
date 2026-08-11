package com.tingyao.ai.newapi.domain.relay.protocol.gemini;

import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
public class GeminiNativeRequest {

    private final String model;
    private final String action;
    private final boolean stream;
    private final ValidatedRelayChatRequest relayRequest;

    public GeminiNativeRequest(String model,
                               String action,
                               boolean stream,
                               ValidatedRelayChatRequest relayRequest) {
        this.model = model;
        this.action = action;
        this.stream = stream;
        this.relayRequest = relayRequest;
    }

    public String getModel() {
        return model;
    }

    public String getAction() {
        return action;
    }

    public boolean isStream() {
        return stream;
    }

    public ValidatedRelayChatRequest getRelayRequest() {
        return relayRequest;
    }
}
