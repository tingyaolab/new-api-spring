package com.tingyao.ai.newapi.domain.relay.realtime.openai.transport;

/** 屏蔽 JDK WebSocket 细节的 Realtime 上游会话。 */
public interface RealtimeUpstreamSession {

    void sendText(String payload);

    void sendBinary(byte[] payload);

    void close(int statusCode, String reason);

    void abort();
}
