package com.tingyao.ai.newapi.domain.relay.common;

/** 非流式 Relay 协议适配器的统一上游调用边界。 */
public interface RelayNonStreamUpstreamClient {

    RelayHttpResponse invoke(RelayContext relayContext);
}
