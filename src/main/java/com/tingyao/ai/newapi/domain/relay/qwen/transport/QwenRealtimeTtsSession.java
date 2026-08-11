package com.tingyao.ai.newapi.domain.relay.qwen.transport;

public interface QwenRealtimeTtsSession extends AutoCloseable {

    void start();

    void appendText(String text);

    void endInput();

    @Override
    void close();
}
