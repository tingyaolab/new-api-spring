package com.tingyao.ai.newapi.web.websocket.realtimeasr;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.token.auth.TokenAuthService;
import com.tingyao.ai.newapi.domain.token.auth.TokenContextFactory;
import com.tingyao.ai.newapi.domain.token.auth.ValidatedToken;
import com.tingyao.ai.newapi.domain.token.auth.WebSocketTokenExtractor;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/** 在 WebSocket 升级前验证令牌，并保存异步会话需要的令牌上下文。 */
@Component
public class RealtimeAsrHandshakeInterceptor implements HandshakeInterceptor {

    public static final String TOKEN_CONTEXT_ATTRIBUTE = "realtime_token_context";
    private final TokenAuthService tokenAuthService;
    private final TokenContextFactory tokenContextFactory;
    private final WebSocketTokenExtractor webSocketTokenExtractor;
    private final ClientIpResolver clientIpResolver;

    public RealtimeAsrHandshakeInterceptor(TokenAuthService tokenAuthService,
                                           TokenContextFactory tokenContextFactory,
                                           WebSocketTokenExtractor webSocketTokenExtractor,
                                           ClientIpResolver clientIpResolver) {
        this.tokenAuthService = tokenAuthService;
        this.tokenContextFactory = tokenContextFactory;
        this.webSocketTokenExtractor = webSocketTokenExtractor;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler webSocketHandler, Map<String, Object> attributes) {
        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        try {
            HttpServletRequest httpServletRequest = servletRequest.getServletRequest();
            String rawToken = webSocketTokenExtractor.extract(httpServletRequest).orElse(null);
            ValidatedToken validatedToken = tokenAuthService.validate(
                    rawToken, false, clientIpResolver.resolve(httpServletRequest)
            );
            TokenContext tokenContext = tokenContextFactory.create(validatedToken);
            attributes.put(TOKEN_CONTEXT_ATTRIBUTE, tokenContext);
            return true;
        } catch (RuntimeException exception) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler webSocketHandler, Exception exception) {
    }

}
