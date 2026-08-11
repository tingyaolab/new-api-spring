package com.tingyao.ai.newapi.web.websocket.realtimeasr;

import com.tingyao.ai.newapi.common.context.TokenContext;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** 接收流式 ASR 文本帧，并将 WebSocket 生命周期委托给会话服务。 */
@Component
public class RealtimeAsrWebSocketHandler extends TextWebSocketHandler {

    private final RealtimeAsrWebSocketSessionService sessionService;

    public RealtimeAsrWebSocketHandler(RealtimeAsrWebSocketSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Map<String, Object> attributes = session.getAttributes();
        Object tokenContext = attributes.get(RealtimeAsrHandshakeInterceptor.TOKEN_CONTEXT_ATTRIBUTE);
        if (!(tokenContext instanceof TokenContext context)) {
            throw new IllegalStateException("Realtime ASR token context is missing");
        }
        sessionService.open(session, context);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        sessionService.handleTextMessage(session, message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessionService.close(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        sessionService.close(session);
    }
}
