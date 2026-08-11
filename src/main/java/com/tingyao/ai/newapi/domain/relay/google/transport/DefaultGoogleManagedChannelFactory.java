package com.tingyao.ai.newapi.domain.relay.google.transport;

import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import org.springframework.stereotype.Component;

/** 统一创建 Google gRPC channel，避免业务会话直接管理连接参数。 */
@Component
public class DefaultGoogleManagedChannelFactory implements GoogleManagedChannelFactory {

    @Override
    public ManagedChannel create(GoogleGrpcCallConfig callConfig) {
        ManagedChannelBuilder<?> builder = ManagedChannelBuilder.forTarget(callConfig.getEndpoint());
        if (callConfig.isTransportSecurityEnabled()) {
            builder.useTransportSecurity();
        } else {
            builder.usePlaintext();
        }
        return builder.build();
    }
}
