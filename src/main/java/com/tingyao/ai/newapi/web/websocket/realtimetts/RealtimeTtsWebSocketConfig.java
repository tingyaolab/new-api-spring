package com.tingyao.ai.newapi.web.websocket.realtimetts;

import com.tingyao.ai.newapi.web.websocket.realtimeasr.RealtimeAsrHandshakeInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** 注册项目扩展的流式 TTS WebSocket。 */
@Configuration
@EnableWebSocket
public class RealtimeTtsWebSocketConfig implements WebSocketConfigurer {

    static final String ENDPOINT = "/v1/audio/speech/realtime";
    private final RealtimeTtsWebSocketHandler handler;
    private final RealtimeAsrHandshakeInterceptor handshakeInterceptor;

    public RealtimeTtsWebSocketConfig(RealtimeTtsWebSocketHandler handler,
                                      RealtimeAsrHandshakeInterceptor handshakeInterceptor) {
        this.handler = handler;
        this.handshakeInterceptor = handshakeInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, ENDPOINT).addInterceptors(handshakeInterceptor);
    }
}
