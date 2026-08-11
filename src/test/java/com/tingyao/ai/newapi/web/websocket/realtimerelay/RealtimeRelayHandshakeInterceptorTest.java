package com.tingyao.ai.newapi.web.websocket.realtimerelay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.perf.management.PerformanceManagementService;
import com.tingyao.ai.newapi.domain.perf.management.model.SystemPerformanceCheckResult;
import com.tingyao.ai.newapi.domain.ratelimit.ModelRequestRateLimitDecision;
import com.tingyao.ai.newapi.domain.ratelimit.ModelRequestRateLimitService;
import com.tingyao.ai.newapi.domain.relay.realtime.RealtimeRouteContextFactory;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.RealtimeUpstreamTarget;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.transport.RealtimeUpstreamTargetFactory;
import com.tingyao.ai.newapi.domain.token.auth.TokenAuthService;
import com.tingyao.ai.newapi.domain.token.auth.TokenContextFactory;
import com.tingyao.ai.newapi.domain.token.auth.ValidatedToken;
import com.tingyao.ai.newapi.domain.token.auth.WebSocketTokenExtractor;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.socket.WebSocketHandler;

class RealtimeRelayHandshakeInterceptorTest {

    @Test
    void shouldAuthenticateRateLimitRouteAndRemoveClientCredentialHeaders() {
        TokenAuthService tokenAuthService = mock(TokenAuthService.class);
        TokenContextFactory tokenContextFactory = mock(TokenContextFactory.class);
        WebSocketTokenExtractor tokenExtractor = mock(WebSocketTokenExtractor.class);
        RealtimeRouteContextFactory routeContextFactory = mock(RealtimeRouteContextFactory.class);
        RealtimeUpstreamTargetFactory targetFactory = mock(RealtimeUpstreamTargetFactory.class);
        PerformanceManagementService performanceService = mock(PerformanceManagementService.class);
        ModelRequestRateLimitService rateLimitService = mock(ModelRequestRateLimitService.class);
        RealtimeRelayHandshakeInterceptor interceptor = new RealtimeRelayHandshakeInterceptor(
                tokenAuthService, tokenContextFactory, tokenExtractor, routeContextFactory, targetFactory,
                performanceService, rateLimitService, new ClientIpResolver());
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/v1/realtime");
        servletRequest.addParameter("model", "gpt-realtime");
        servletRequest.addHeader("Authorization", "Bearer client-key");
        servletRequest.addHeader("Sec-WebSocket-Protocol",
                "realtime, openai-insecure-api-key.client-key, openai-beta.realtime-v1");
        servletRequest.addHeader("X-Trace-Id", "trace");
        ServletServerHttpRequest request = new ServletServerHttpRequest(servletRequest);
        ValidatedToken validatedToken = mock(ValidatedToken.class);
        TokenContext tokenContext = tokenContext();
        RealtimeRouteContext routeContext = mock(RealtimeRouteContext.class);
        RealtimeUpstreamTarget target = new RealtimeUpstreamTarget(
                URI.create("wss://api.example.com/v1/realtime?model=gpt-realtime"), Map.of(), java.util.List.of());
        when(performanceService.checkSystemPerformance()).thenReturn(SystemPerformanceCheckResult.allowed());
        when(tokenExtractor.extract(servletRequest)).thenReturn(Optional.of("client-key"));
        when(tokenExtractor.usesProtocolAuthentication(servletRequest)).thenReturn(true);
        when(tokenAuthService.validate("client-key", false, "127.0.0.1")).thenReturn(validatedToken);
        when(tokenContextFactory.create(validatedToken)).thenReturn(tokenContext);
        when(rateLimitService.checkBeforeRequest(tokenContext)).thenReturn(ModelRequestRateLimitDecision.allowed());
        when(routeContextFactory.build(eq(tokenContext), any())).thenReturn(routeContext);
        when(targetFactory.create(eq(routeContext), any(), eq(true))).thenReturn(target);
        Map<String, Object> attributes = new HashMap<>();

        boolean accepted = interceptor.beforeHandshake(request, mock(ServerHttpResponse.class),
                mock(WebSocketHandler.class), attributes);
        interceptor.afterHandshake(request, mock(ServerHttpResponse.class), mock(WebSocketHandler.class), null);

        assertThat(accepted).isTrue();
        assertThat(attributes)
                .containsEntry(RealtimeRelayHandshakeInterceptor.ROUTE_CONTEXT_ATTRIBUTE, routeContext)
                .containsEntry(RealtimeRelayHandshakeInterceptor.UPSTREAM_TARGET_ATTRIBUTE, target);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> headerCaptor = ArgumentCaptor.forClass(Map.class);
        verify(targetFactory).create(eq(routeContext), headerCaptor.capture(), eq(true));
        assertThat(headerCaptor.getValue())
                .containsEntry("X-Trace-Id", "trace")
                .doesNotContainKeys("Authorization", "Sec-WebSocket-Protocol");
        verify(rateLimitService).recordSuccessfulRequest(tokenContext);
    }

    private TokenContext tokenContext() {
        return new TokenContext(1, 2, "token", 100, 0, false, false,
                "", "default", false, null, -1L, false);
    }
}
