package com.tingyao.ai.newapi.domain.relay.google.tts.transport;

import com.tingyao.ai.newapi.domain.relay.google.tts.model.GoogleStreamingTtsStartRequest;

public interface GoogleStreamingTtsSession extends AutoCloseable {

    void start(GoogleStreamingTtsStartRequest request);

    void appendText(String text);

    void endInput();

    @Override
    void close();
}
