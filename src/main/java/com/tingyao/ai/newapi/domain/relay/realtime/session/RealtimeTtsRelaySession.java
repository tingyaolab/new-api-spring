package com.tingyao.ai.newapi.domain.relay.realtime.session;

public interface RealtimeTtsRelaySession extends AutoCloseable {

    void appendText(String text);

    void endInput();

    boolean canRetryBeforeOutput();

    @Override
    void close();
}
