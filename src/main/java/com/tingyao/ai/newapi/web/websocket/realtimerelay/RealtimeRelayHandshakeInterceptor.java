package com.tingyao.ai.newapi.web.websocket.realtimerelay;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.relay.realtime.RealtimeRouteContextFactory;
import com.tingyao.ai.newapi.domain.perf.management.PerformanceManagementService;
import com.tingyao.ai.newapi.domain.perf.management.model.SystemPerformanceCheckResult;
import com.tingyao.ai.newapi.domain.ratelimit.ModelRequestRateLimitDecision;
import com.tingyao.ai.newapi.domain.ratelimit.ModelRequestRateLimitService;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.RealtimeUpstreamTarget;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.transport.RealtimeUpstreamTargetFactory;
import com.tingyao.ai.newapi.domain.token.auth.TokenAuthService;
import com.tingyao.ai.newapi.domain.token.auth.TokenContextFactory;
import com.tingyao.ai.newapi.domain.token.auth.ValidatedToken;
import com.tingyao.ai.newapi.domain.token.auth.WebSocketTokenExtractor;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/** 在升级前完成 `/v1/realtime` 的令牌校验、模型选路和上游目标构建。 */
@Component
public class RealtimeRelayHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ROUTE_CONTEXT_ATTRIBUTE = "realtime_relay_route_context";
    public static final String UPSTREAM_TARGET_ATTRIBUTE = "realtime_relay_upstream_target";
    private static final String TOKEN_CONTEXT_ATTRIBUTE = "realtime_relay_token_context";

    private static final Logger log = LoggerFactory.getLogger(RealtimeRelayHandshakeInterceptor.class);
    private static final String REQUEST_PATH = "/v1/realtime";
    private static final Set<String> SENSITIVE_HEADERS = Set.of(
            "authorization", "x-api-key", "x-goog-api-key", "sec-websocket-protocol", "cookie");

    private final TokenAuthService tokenAuthService;
    private final TokenContextFactory tokenContextFactory;
    private final WebSocketTokenExtractor webSocketTokenExtractor;
    private final RealtimeRouteContextFactory routeContextFactory;
    private final RealtimeUpstreamTargetFactory upstreamTargetFactory;
    private final PerformanceManagementService performanceManagementService;
    private final ModelRequestRateLimitService modelRequestRateLimitService;
    private final ClientIpResolver clientIpResolver;

    public RealtimeRelayHandshakeInterceptor(TokenAuthService tokenAuthService,
                                             TokenContextFactory tokenContextFactory,
                                             WebSocketTokenExtractor webSocketTokenExtractor,
                                             RealtimeRouteContextFactory routeContextFactory,
                                             RealtimeUpstreamTargetFactory upstreamTargetFactory,
                                             PerformanceManagementService performanceManagementService,
                                             ModelRequestRateLimitService modelRequestRateLimitService,
                                             ClientIpResolver clientIpResolver) {
        this.tokenAuthService = tokenAuthService;
        this.tokenContextFactory = tokenContextFactory;
        this.webSocketTokenExtractor = webSocketTokenExtractor;
        this.routeContextFactory = routeContextFactory;
        this.upstreamTargetFactory = upstreamTargetFactory;
        this.performanceManagementService = performanceManagementService;
        this.modelRequestRateLimitService = modelRequestRateLimitService;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler webSocketHandler, Map<String, Object> attributes) {
        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        HttpServletRequest httpRequest = servletRequest.getServletRequest();
        try {
            SystemPerformanceCheckResult performanceResult = performanceManagementService.checkSystemPerformance();
            if (!performanceResult.isAllowed()) {
                log.warn("Realtime relay handshake rejected by performance guard, reason={}",
                        performanceResult.getReasonCode());
                response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
                return false;
            }
            String rawToken = webSocketTokenExtractor.extract(httpRequest).orElse(null);
            ValidatedToken validatedToken = tokenAuthService.validate(
                    rawToken, false, clientIpResolver.resolve(httpRequest)
            );
            TokenContext tokenContext = tokenContextFactory.create(validatedToken);
            ModelRequestRateLimitDecision rateLimitDecision = modelRequestRateLimitService.checkBeforeRequest(tokenContext);
            if (!rateLimitDecision.isAllowed()) {
                response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                return false;
            }
            String model = httpRequest.getParameter("model");
            Map<String, String> safeHeaders = extractSafeHeaders(httpRequest);
            RealtimeRouteContext routeContext = routeContextFactory.build(tokenContext,
                    new RealtimeRouteRequest(model, REQUEST_PATH, null, safeHeaders, 0,
                            tokenContext.getSpecificChannelId()));
            boolean protocolAuthentication = webSocketTokenExtractor.usesProtocolAuthentication(httpRequest);
            RealtimeUpstreamTarget upstreamTarget = upstreamTargetFactory.create(routeContext, safeHeaders,
                    protocolAuthentication);
            attributes.put(ROUTE_CONTEXT_ATTRIBUTE, routeContext);
            attributes.put(UPSTREAM_TARGET_ATTRIBUTE, upstreamTarget);
            httpRequest.setAttribute(TOKEN_CONTEXT_ATTRIBUTE, tokenContext);
            return true;
        } catch (BusinessException exception) {
            response.setStatusCode(HttpStatus.valueOf(exception.getResponseStatusCode()));
            return false;
        } catch (RuntimeException exception) {
            log.error("Realtime relay handshake preparation failed", exception);
            response.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler webSocketHandler, Exception exception) {
        if (exception != null || !(request instanceof ServletServerHttpRequest servletRequest)) {
            return;
        }
        Object tokenContext = servletRequest.getServletRequest().getAttribute(TOKEN_CONTEXT_ATTRIBUTE);
        if (tokenContext instanceof TokenContext context) {
            modelRequestRateLimitService.recordSuccessfulRequest(context);
        }
    }

    private Map<String, String> extractSafeHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        Enumeration<String> names = request.getHeaderNames();
        if (names == null) {
            return headers;
        }
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            if (name == null || SENSITIVE_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
                continue;
            }
            String value = request.getHeader(name);
            if (value != null && !value.isBlank()) {
                headers.put(name, value);
            }
        }
        return headers;
    }
}
