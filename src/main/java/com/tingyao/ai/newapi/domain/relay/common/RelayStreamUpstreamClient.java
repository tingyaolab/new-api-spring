package com.tingyao.ai.newapi.domain.relay.common;

/** 流式协议适配器只负责建立上游 SSE 连接。 */
public interface RelayStreamUpstreamClient {

    RelayStreamUpstreamResponse openStream(RelayContext relayContext);
}
