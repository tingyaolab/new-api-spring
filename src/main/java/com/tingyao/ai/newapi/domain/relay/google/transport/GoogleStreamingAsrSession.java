package com.tingyao.ai.newapi.domain.relay.google.transport;

import com.tingyao.ai.newapi.domain.relay.google.model.GoogleStreamingAsrStartRequest;

public interface GoogleStreamingAsrSession extends AutoCloseable {

    void start(GoogleStreamingAsrStartRequest request);

    void appendAudio(byte[] audioBytes);

    void endInput();

    @Override
    void close();
}
