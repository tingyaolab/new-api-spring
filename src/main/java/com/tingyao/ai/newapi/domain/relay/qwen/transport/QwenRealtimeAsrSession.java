package com.tingyao.ai.newapi.domain.relay.qwen.transport;

/** Qwen-ASR 原生 WebSocket 会话。 */
public interface QwenRealtimeAsrSession extends AutoCloseable {

    void start();

    void appendAudio(byte[] audioBytes);

    void endInput();

    @Override
    void close();
}
