package com.tingyao.ai.newapi.web.websocket.realtimetts;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsRelaySession;
import org.springframework.web.socket.WebSocketSession;

/** 保存流式 TTS WebSocket 与上游会话的关联状态。 */
public class RealtimeTtsWebSocketSessionState {

    private final WebSocketSession socket;
    private final TokenContext tokenContext;
    private RealtimeTtsRelaySession relaySession;

    public RealtimeTtsWebSocketSessionState(WebSocketSession socket, TokenContext tokenContext) {
        this.socket = socket;
        this.tokenContext = tokenContext;
    }

    public WebSocketSession getSocket() { return socket; }
    public TokenContext getTokenContext() { return tokenContext; }
    public RealtimeTtsRelaySession getRelaySession() { return relaySession; }
    public void setRelaySession(RealtimeTtsRelaySession relaySession) { this.relaySession = relaySession; }
    public void close() { if (relaySession != null) relaySession.close(); }
}
