package com.tingyao.ai.newapi.domain.channel.google.realtime.tts.config;

import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.tts.model.GoogleStreamingTtsStartRequest;

/** Google 实时语音合成渠道的已解析运行时快照。 */
public class GoogleStreamingTtsChannelConfig {

    private final GoogleGrpcCallConfig grpcCallConfig;
    private final GoogleStreamingTtsStartRequest startRequest;

    public GoogleStreamingTtsChannelConfig(GoogleGrpcCallConfig grpcCallConfig,
                                           GoogleStreamingTtsStartRequest startRequest) {
        this.grpcCallConfig = grpcCallConfig;
        this.startRequest = startRequest;
    }

    public GoogleGrpcCallConfig getGrpcCallConfig() {
        return grpcCallConfig;
    }

    public GoogleStreamingTtsStartRequest getStartRequest() {
        return startRequest;
    }
}
