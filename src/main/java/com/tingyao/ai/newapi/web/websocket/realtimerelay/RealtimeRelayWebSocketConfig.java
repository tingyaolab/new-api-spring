package com.tingyao.ai.newapi.web.websocket.realtimerelay;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** 注册 Go 兼容的 `/v1/realtime` WebSocket 代理入口。 */
@Configuration
@EnableWebSocket
public class RealtimeRelayWebSocketConfig implements WebSocketConfigurer {

    static final String ENDPOINT = "/v1/realtime";

    private final RealtimeRelayWebSocketHandler handler;
    private final RealtimeRelayHandshakeInterceptor handshakeInterceptor;

    public RealtimeRelayWebSocketConfig(RealtimeRelayWebSocketHandler handler,
                                        RealtimeRelayHandshakeInterceptor handshakeInterceptor) {
        this.handler = handler;
        this.handshakeInterceptor = handshakeInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, ENDPOINT)
                .addInterceptors(handshakeInterceptor)
                // Go Upgrader.CheckOrigin 固定返回 true，保留浏览器客户端兼容性。
                .setAllowedOriginPatterns("*");
    }
}
