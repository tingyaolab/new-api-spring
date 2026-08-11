package com.tingyao.ai.newapi.domain.relay.google.model;

/** Google gRPC 调用所需的运行时连接信息。 */
public class GoogleGrpcCallConfig {

    private final String endpoint;
    private final String accessToken;
    private final int deadlineSeconds;
    private final boolean transportSecurityEnabled;

    public GoogleGrpcCallConfig(String endpoint, String accessToken, int deadlineSeconds,
                                boolean transportSecurityEnabled) {
        this.endpoint = endpoint;
        this.accessToken = accessToken;
        this.deadlineSeconds = deadlineSeconds;
        this.transportSecurityEnabled = transportSecurityEnabled;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public int getDeadlineSeconds() {
        return deadlineSeconds;
    }

    public boolean isTransportSecurityEnabled() {
        return transportSecurityEnabled;
    }
}
