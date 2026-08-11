package com.tingyao.ai.newapi.web.websocket.realtimerelay;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.billing.OpenAiRealtimeBillingCoordinator;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.billing.OpenAiRealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.config.RealtimeRelayProperties;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.RealtimeUpstreamTarget;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.transport.RealtimeUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.transport.RealtimeUpstreamSession;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

/** 管理 `/v1/realtime` 客户端会话与上游桥接对象的生命周期。 */
@Service
public class RealtimeRelayWebSocketSessionService {

    private static final Logger log = LoggerFactory.getLogger(RealtimeRelayWebSocketSessionService.class);

    private final RealtimeUpstreamClient upstreamClient;
    private final RealtimeRelayProperties properties;
    private final OpenAiRealtimeBillingCoordinator billingCoordinator;
    private final Map<String, RealtimeConnectionBridge> bridges = new ConcurrentHashMap<>();

    public RealtimeRelayWebSocketSessionService(RealtimeUpstreamClient upstreamClient,
                                                RealtimeRelayProperties properties,
                                                OpenAiRealtimeBillingCoordinator billingCoordinator) {
        this.upstreamClient = upstreamClient;
        this.properties = properties;
        this.billingCoordinator = billingCoordinator;
    }

    public void open(WebSocketSession rawSession) {
        RealtimeRouteContext routeContext = requiredAttribute(rawSession,
                RealtimeRelayHandshakeInterceptor.ROUTE_CONTEXT_ATTRIBUTE, RealtimeRouteContext.class);
        RealtimeUpstreamTarget upstreamTarget = requiredAttribute(rawSession,
                RealtimeRelayHandshakeInterceptor.UPSTREAM_TARGET_ATTRIBUTE, RealtimeUpstreamTarget.class);
        WebSocketSession clientSession = new ConcurrentWebSocketSessionDecorator(rawSession,
                Math.max(1, properties.getClientSendTimeoutMillis()),
                Math.max(1024, properties.getClientSendBufferBytes()));
        String requestId = RequestContextHolder.getRequestId();
        if (requestId == null || requestId.isBlank()) {
            requestId = rawSession.getId();
        }
        OpenAiRealtimeBillingSession billingSession = billingCoordinator.open(rawSession.getId(), requestId,
                routeContext);
        RealtimeConnectionBridge bridge = new RealtimeConnectionBridge(clientSession, routeContext, billingSession,
                () -> bridges.remove(rawSession.getId()));
        bridges.put(rawSession.getId(), bridge);
        try {
            RealtimeUpstreamSession upstreamSession = upstreamClient.open(upstreamTarget, bridge);
            bridge.attach(upstreamSession);
            log.info("Realtime relay session connected, sessionId={}, channelId={}, model={}",
                    rawSession.getId(), routeContext.getSelectedChannel().getId(), routeContext.getRequestModel());
        } catch (RuntimeException exception) {
            bridge.fail("upstream_connect", exception);
        }
    }

    public void forwardText(WebSocketSession session, String payload) {
        RealtimeConnectionBridge bridge = bridges.get(session.getId());
        if (bridge == null) {
            closeMissingBridge(session);
            return;
        }
        bridge.forwardClientText(payload);
    }

    public void forwardBinary(WebSocketSession session, byte[] payload) {
        RealtimeConnectionBridge bridge = bridges.get(session.getId());
        if (bridge == null) {
            closeMissingBridge(session);
            return;
        }
        bridge.forwardClientBinary(payload);
    }

    public void close(WebSocketSession session, CloseStatus status) {
        RealtimeConnectionBridge bridge = bridges.remove(session.getId());
        if (bridge != null) {
            bridge.closeFromClient(status == null ? CloseStatus.NORMAL : status);
        }
    }

    public void fail(WebSocketSession session, Throwable error) {
        RealtimeConnectionBridge bridge = bridges.remove(session.getId());
        if (bridge != null) {
            bridge.fail("client_transport_error", error);
        }
    }

    private <T> T requiredAttribute(WebSocketSession session, String name, Class<T> type) {
        Object value = session.getAttributes().get(name);
        if (!type.isInstance(value)) {
            throw new IllegalStateException("Realtime relay handshake attribute is missing: " + name);
        }
        return type.cast(value);
    }

    private void closeMissingBridge(WebSocketSession session) {
        try {
            if (session.isOpen()) {
                session.close(CloseStatus.SERVER_ERROR);
            }
        } catch (IOException exception) {
            log.debug("Realtime client close failed without bridge, sessionId={}", session.getId(), exception);
        }
    }
}
