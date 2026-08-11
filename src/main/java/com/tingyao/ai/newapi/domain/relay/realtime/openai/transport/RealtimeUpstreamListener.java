package com.tingyao.ai.newapi.domain.relay.realtime.openai.transport;

/** 接收上游 Realtime WebSocket 的完整消息和终止信号。 */
public interface RealtimeUpstreamListener {

    void onText(String payload);

    void onBinary(byte[] payload);

    void onClosed(int statusCode, String reason);

    void onError(Throwable error);
}
