package com.tingyao.ai.newapi.domain.relay.realtime.session;

public interface RealtimeTtsAudioListener {

    void onAudioChunk(byte[] audioBytes);

    /** 上游终态可提供输出音频 token 时，用于会话级实际结算。 */
    default void onOutputAudioTokensReported(int outputAudioTokens) {
        // 默认实现保留给不提供实时 usage 的渠道。
    }

    void onError(Throwable throwable);

    void onCompleted();
}
