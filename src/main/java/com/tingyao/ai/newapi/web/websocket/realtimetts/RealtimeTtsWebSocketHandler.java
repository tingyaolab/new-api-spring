package com.tingyao.ai.newapi.web.websocket.realtimetts;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.web.websocket.realtimeasr.RealtimeAsrHandshakeInterceptor;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/** 接收流式 TTS 控制帧，并委托会话服务管理上游连接。 */
@Component
public class RealtimeTtsWebSocketHandler extends TextWebSocketHandler {

    private final RealtimeTtsWebSocketSessionService sessionService;

    public RealtimeTtsWebSocketHandler(RealtimeTtsWebSocketSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Map<String, Object> attributes = session.getAttributes();
        Object tokenContext = attributes.get(RealtimeAsrHandshakeInterceptor.TOKEN_CONTEXT_ATTRIBUTE);
        if (!(tokenContext instanceof TokenContext context)) {
            throw new IllegalStateException("Realtime TTS token context is missing");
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
