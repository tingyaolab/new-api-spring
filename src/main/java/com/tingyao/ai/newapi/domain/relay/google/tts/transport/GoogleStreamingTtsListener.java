package com.tingyao.ai.newapi.domain.relay.google.tts.transport;

public interface GoogleStreamingTtsListener {

    void onAudioChunk(byte[] audioBytes);

    void onError(Throwable throwable);

    void onCompleted();
}
