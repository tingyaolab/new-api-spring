package com.tingyao.ai.newapi.domain.channel.google.realtime.config;

import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleStreamingAsrStartRequest;

/** Google 实时转写渠道的已解析运行时快照。 */
public class GoogleStreamingAsrChannelConfig {

    private final GoogleGrpcCallConfig grpcCallConfig;
    private final GoogleStreamingAsrStartRequest startRequest;

    public GoogleStreamingAsrChannelConfig(GoogleGrpcCallConfig grpcCallConfig,
                                           GoogleStreamingAsrStartRequest startRequest) {
        this.grpcCallConfig = grpcCallConfig;
        this.startRequest = startRequest;
    }

    public GoogleGrpcCallConfig getGrpcCallConfig() {
        return grpcCallConfig;
    }

    public GoogleStreamingAsrStartRequest getStartRequest() {
        return startRequest;
    }
}
