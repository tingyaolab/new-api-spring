package com.tingyao.ai.newapi.web.websocket.realtimeasr;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** 注册新增的流式 ASR WebSocket，不覆盖 Go 复现用的 /v1/realtime。 */
@Configuration
@EnableWebSocket
public class RealtimeAsrWebSocketConfig implements WebSocketConfigurer {

    static final String ENDPOINT = "/v1/audio/transcriptions/realtime";

    private final RealtimeAsrWebSocketHandler handler;
    private final RealtimeAsrHandshakeInterceptor handshakeInterceptor;

    public RealtimeAsrWebSocketConfig(RealtimeAsrWebSocketHandler handler,
                                      RealtimeAsrHandshakeInterceptor handshakeInterceptor) {
        this.handler = handler;
        this.handshakeInterceptor = handshakeInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, ENDPOINT)
                .addInterceptors(handshakeInterceptor);
    }
}
