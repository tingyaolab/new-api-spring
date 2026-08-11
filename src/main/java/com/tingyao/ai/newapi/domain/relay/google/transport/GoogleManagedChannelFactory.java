package com.tingyao.ai.newapi.domain.relay.google.transport;

import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import io.grpc.ManagedChannel;

public interface GoogleManagedChannelFactory {

    ManagedChannel create(GoogleGrpcCallConfig callConfig);
}
