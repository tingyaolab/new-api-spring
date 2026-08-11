package com.tingyao.ai.newapi.web.websocket.realtimerelay;

import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.SubProtocolCapable;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

/** 将 Realtime WebSocket 帧委托给会话服务，不在接入层处理协议业务。 */
@Component
public class RealtimeRelayWebSocketHandler extends AbstractWebSocketHandler implements SubProtocolCapable {

    private final RealtimeRelayWebSocketSessionService sessionService;

    public RealtimeRelayWebSocketHandler(RealtimeRelayWebSocketSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessionService.open(session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        sessionService.forwardText(session, message.getPayload());
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        byte[] payload = new byte[message.getPayloadLength()];
        message.getPayload().get(payload);
        sessionService.forwardBinary(session, payload);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessionService.close(session, status);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        sessionService.fail(session, exception);
    }

    @Override
    public List<String> getSubProtocols() {
        return List.of("realtime");
    }
}
