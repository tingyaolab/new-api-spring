package com.tingyao.ai.newapi.domain.relay.realtime.session;

/** 实时 ASR 上游会话的统一账务与生命周期边界。 */
public interface RealtimeAsrRelaySession extends AutoCloseable {

    int appendAudio(byte[] audioBytes, int sampleRateHertz, int channelCount);

    void endInput();

    boolean canRetryBeforeMedia();

    @Override
    void close();
}
