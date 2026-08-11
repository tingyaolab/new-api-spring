package com.tingyao.ai.newapi.web.websocket.realtimeasr;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeAsrRelaySession;
import org.springframework.web.socket.WebSocketSession;

/** 保存一个流式 ASR WebSocket 与上游 Google 会话的关联状态。 */
public class RealtimeAsrWebSocketSessionState {

    private final WebSocketSession webSocketSession;
    private final TokenContext tokenContext;
    private RealtimeAsrRelaySession relaySession;
    private RealtimeRouteRequest routeRequest;
    private long transcriptionSequence;
    private String activeTranscriptItemId;
    private boolean inputFinished;
    private boolean closed;
    private boolean retrying;
    private boolean asynchronousRetryUsed;

    public RealtimeAsrWebSocketSessionState(WebSocketSession webSocketSession, TokenContext tokenContext) {
        this.webSocketSession = webSocketSession;
        this.tokenContext = tokenContext;
    }

    public WebSocketSession getWebSocketSession() {
        return webSocketSession;
    }

    public TokenContext getTokenContext() {
        return tokenContext;
    }

    public synchronized RealtimeAsrRelaySession getRelaySession() {
        return relaySession;
    }

    public synchronized void attachRelaySession(RealtimeAsrRelaySession relaySession,
                                                RealtimeRouteRequest routeRequest) {
        if (closed || this.relaySession != null) {
            throw new IllegalStateException("Realtime ASR session is already initialized");
        }
        this.relaySession = relaySession;
        this.routeRequest = routeRequest;
    }

    public synchronized boolean markInputFinished() {
        if (closed || inputFinished) {
            return false;
        }
        inputFinished = true;
        return true;
    }

    public synchronized boolean isInputFinished() {
        return inputFinished;
    }

    /** 只允许在尚未发送媒体且尚未收到上游事件时重连一次。 */
    public synchronized RealtimeAsrRelaySession beginAsynchronousRetry() {
        if (closed || retrying || asynchronousRetryUsed || relaySession == null
                || !relaySession.canRetryBeforeMedia()) {
            return null;
        }
        retrying = true;
        asynchronousRetryUsed = true;
        return relaySession;
    }

    public synchronized RealtimeRouteRequest getRouteRequest() {
        return routeRequest;
    }

    public synchronized void replaceRelaySession(RealtimeAsrRelaySession expectedSession,
                                                  RealtimeAsrRelaySession replacementSession) {
        if (closed || relaySession != expectedSession) {
            throw new IllegalStateException("Realtime ASR session retry is no longer active");
        }
        relaySession = replacementSession;
    }

    public synchronized void completeAsynchronousRetry() {
        retrying = false;
    }

    public synchronized boolean isRetrying() {
        return retrying;
    }

    public synchronized String beginTranscriptItem() {
        transcriptionSequence++;
        activeTranscriptItemId = "asr-" + transcriptionSequence;
        return activeTranscriptItemId;
    }

    public synchronized String currentTranscriptItemId() {
        if (activeTranscriptItemId == null) {
            return beginTranscriptItem();
        }
        return activeTranscriptItemId;
    }

    public synchronized void completeTranscriptItem() {
        activeTranscriptItemId = null;
    }

    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        retrying = false;
        if (relaySession != null) {
            relaySession.close();
        }
    }
}
