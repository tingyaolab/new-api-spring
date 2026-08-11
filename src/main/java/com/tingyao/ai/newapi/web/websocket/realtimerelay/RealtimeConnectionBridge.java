package com.tingyao.ai.newapi.web.websocket.realtimerelay;

import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.billing.OpenAiRealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.transport.RealtimeUpstreamListener;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.transport.RealtimeUpstreamSession;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** 串联客户端与上游连接，并保证任一侧终止时只执行一次统一收尾。 */
public class RealtimeConnectionBridge implements RealtimeUpstreamListener {

    private static final Logger log = LoggerFactory.getLogger(RealtimeConnectionBridge.class);

    private final WebSocketSession clientSession;
    private final RealtimeRouteContext routeContext;
    private final Runnable terminationCallback;
    private final OpenAiRealtimeBillingSession billingSession;
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile RealtimeUpstreamSession upstreamSession;

    public RealtimeConnectionBridge(WebSocketSession clientSession,
                                    RealtimeRouteContext routeContext,
                                    OpenAiRealtimeBillingSession billingSession,
                                    Runnable terminationCallback) {
        this.clientSession = clientSession;
        this.routeContext = routeContext;
        this.billingSession = billingSession;
        this.terminationCallback = terminationCallback;
    }

    public void attach(RealtimeUpstreamSession upstreamSession) {
        this.upstreamSession = upstreamSession;
        if (closed.get()) {
            upstreamSession.abort();
        }
    }

    public void forwardClientText(String payload) {
        try {
            requireUpstream().sendText(payload);
            billingSession.recordClientEvent(payload);
        } catch (RuntimeException exception) {
            fail("client_to_upstream_write", exception);
        }
    }

    public void forwardClientBinary(byte[] payload) {
        try {
            requireUpstream().sendBinary(payload);
        } catch (RuntimeException exception) {
            fail("client_to_upstream_binary_write", exception);
        }
    }

    public void closeFromClient(CloseStatus status) {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        RealtimeUpstreamSession upstream = upstreamSession;
        if (upstream != null) {
            upstream.close(normalizeCloseCode(status.getCode()), status.getReason());
        }
        terminate("client_closed");
    }

    @Override
    public void onText(String payload) {
        if (closed.get()) {
            return;
        }
        try {
            // response.done 在交付客户端前完成增量扣费，额度不足时终止会话。
            billingSession.recordUpstreamEvent(payload);
            clientSession.sendMessage(new TextMessage(payload));
        } catch (IOException | RuntimeException exception) {
            fail("upstream_to_client_write", exception);
        }
    }

    @Override
    public void onBinary(byte[] payload) {
        if (closed.get()) {
            return;
        }
        try {
            clientSession.sendMessage(new BinaryMessage(payload));
        } catch (IOException | RuntimeException exception) {
            fail("upstream_to_client_binary_write", exception);
        }
    }

    @Override
    public void onClosed(int statusCode, String reason) {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        closeClient(new CloseStatus(normalizeCloseCode(statusCode), safeReason(reason)));
        terminate("upstream_closed");
    }

    @Override
    public void onError(Throwable error) {
        fail("upstream_transport_error", error);
    }

    public void fail(String reason, Throwable error) {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        log.warn("Realtime relay session failed, sessionId={}, channelId={}, model={}, reason={}",
                clientSession.getId(), routeContext.getSelectedChannel().getId(),
                routeContext.getRequestModel(), reason, error);
        RealtimeUpstreamSession upstream = upstreamSession;
        if (upstream != null) {
            upstream.abort();
        }
        closeClient(CloseStatus.SERVER_ERROR);
        terminate(reason);
    }

    private RealtimeUpstreamSession requireUpstream() {
        RealtimeUpstreamSession current = upstreamSession;
        if (current == null) {
            throw new IllegalStateException("Realtime upstream session is not connected");
        }
        return current;
    }

    private void closeClient(CloseStatus status) {
        try {
            if (clientSession.isOpen()) {
                clientSession.close(status);
            }
        } catch (IOException exception) {
            log.debug("Realtime client close failed, sessionId={}", clientSession.getId(), exception);
        }
    }

    private void terminate(String reason) {
        terminationCallback.run();
        try {
            billingSession.close(reason);
        } catch (RuntimeException exception) {
            log.warn("Realtime relay final billing failed, sessionId={}, channelId={}, model={}",
                    clientSession.getId(), routeContext.getSelectedChannel().getId(),
                    routeContext.getRequestModel(), exception);
        }
        log.info("Realtime relay session closed, sessionId={}, channelId={}, model={}, reason={}",
                clientSession.getId(), routeContext.getSelectedChannel().getId(),
                routeContext.getRequestModel(), reason);
    }

    private int normalizeCloseCode(int statusCode) {
        return statusCode >= 1000 && statusCode <= 4999 ? statusCode : CloseStatus.NORMAL.getCode();
    }

    private String safeReason(String reason) {
        return reason == null ? "" : reason;
    }
}
