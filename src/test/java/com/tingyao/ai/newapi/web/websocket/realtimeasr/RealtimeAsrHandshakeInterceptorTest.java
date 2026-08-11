package com.tingyao.ai.newapi.web.websocket.realtimeasr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.token.auth.TokenAuthService;
import com.tingyao.ai.newapi.domain.token.auth.TokenContextFactory;
import com.tingyao.ai.newapi.domain.token.auth.ValidatedToken;
import com.tingyao.ai.newapi.domain.token.auth.WebSocketTokenExtractor;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.socket.WebSocketHandler;

class RealtimeAsrHandshakeInterceptorTest {

    @Test
    void shouldAuthenticateOpenAiCompatibleProtocolToken() {
        TokenAuthService tokenAuthService = mock(TokenAuthService.class);
        TokenContextFactory tokenContextFactory = mock(TokenContextFactory.class);
        WebSocketTokenExtractor webSocketTokenExtractor = new WebSocketTokenExtractor(tokenAuthService);
        RealtimeAsrHandshakeInterceptor interceptor = new RealtimeAsrHandshakeInterceptor(tokenAuthService,
                tokenContextFactory, webSocketTokenExtractor, new ClientIpResolver());
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        servletRequest.addHeader("Sec-WebSocket-Protocol",
                "realtime, openai-insecure-api-key.sk-example, openai-beta.realtime-v1");
        ValidatedToken validatedToken = mock(ValidatedToken.class);
        TokenContext tokenContext = tokenContext();
        when(tokenAuthService.validate(eq("sk-example"), eq(false), eq("127.0.0.1")))
                .thenReturn(validatedToken);
        when(tokenContextFactory.create(validatedToken)).thenReturn(tokenContext);
        Map<String, Object> attributes = new HashMap<>();
        ServerHttpResponse response = mock(ServerHttpResponse.class);

        boolean accepted = interceptor.beforeHandshake(new ServletServerHttpRequest(servletRequest),
                response, mock(WebSocketHandler.class), attributes);

        assertThat(accepted).isTrue();
        assertThat(attributes).containsEntry(RealtimeAsrHandshakeInterceptor.TOKEN_CONTEXT_ATTRIBUTE, tokenContext);
        verify(tokenAuthService).validate("sk-example", false, "127.0.0.1");
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 20, "token", 1000, 0, false, false, "", "default", false,
                null, 0L, false);
    }
}
