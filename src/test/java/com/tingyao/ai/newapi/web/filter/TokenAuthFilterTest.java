package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.token.auth.TokenAuthService;
import com.tingyao.ai.newapi.domain.token.auth.TokenContextFactory;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TokenAuthFilterTest {

    @Test
    void shouldProtectVideoSubmitRoutes() {
        ExposedTokenAuthFilter filter = new ExposedTokenAuthFilter();

        assertThat(filter.shouldFilter(request("POST", "/v1/videos"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/video/generations"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/videos/task_origin/remix"))).isTrue();
    }

    @Test
    void shouldProtectImageGenerationRoute() {
        ExposedTokenAuthFilter filter = new ExposedTokenAuthFilter();

        assertThat(filter.shouldFilter(request("POST", "/v1/images/generations"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/images/edits"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/edits"))).isTrue();
    }

    @Test
    void shouldProtectEmbeddingsRoute() {
        ExposedTokenAuthFilter filter = new ExposedTokenAuthFilter();

        assertThat(filter.shouldFilter(request("POST", "/v1/embeddings"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/engines/text-embedding-004/embeddings"))).isTrue();
    }

    @Test
    void shouldProtectAnthropicMessagesRoute() {
        ExposedTokenAuthFilter filter = new ExposedTokenAuthFilter();

        assertThat(filter.shouldFilter(request("POST", "/v1/messages"))).isTrue();
    }

    @Test
    void shouldProtectVideoFetchRoutes() {
        ExposedTokenAuthFilter filter = new ExposedTokenAuthFilter();

        assertThat(filter.shouldFilter(request("GET", "/v1/videos/task_abc"))).isTrue();
        assertThat(filter.shouldFilter(request("GET", "/v1/video/generations/task_abc"))).isTrue();
    }

    @Test
    void shouldNotTreatVideoContentProxyAsTokenOnlySubmitRoute() {
        ExposedTokenAuthFilter filter = new ExposedTokenAuthFilter();

        assertThat(filter.shouldFilter(request("GET", "/v1/videos/task_abc/content"))).isFalse();
        assertThat(filter.shouldFilter(request("POST", "/v1/videos/task_origin/remix/extra"))).isFalse();
    }

    @Test
    void shouldDelegateRealtimeAsrAuthenticationToWebSocketHandshake() {
        ExposedTokenAuthFilter filter = new ExposedTokenAuthFilter();

        assertThat(filter.shouldFilter(request("GET", "/v1/audio/transcriptions/realtime"))).isFalse();
    }

    @Test
    void shouldProtectNotImplementedRelayRoutes() {
        ExposedTokenAuthFilter filter = new ExposedTokenAuthFilter();

        assertThat(filter.shouldFilter(request("POST", "/v1/images/variations"))).isTrue();
        assertThat(filter.shouldFilter(request("GET", "/v1/files"))).isTrue();
        assertThat(filter.shouldFilter(request("GET", "/v1/files/file_123/content"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/fine-tunes/job_123/cancel"))).isTrue();
        assertThat(filter.shouldFilter(request("DELETE", "/v1/models/gpt-4o"))).isTrue();
    }

    @Test
    void shouldRejectInvalidTokenBeforeVideoSubmitHandler() throws Exception {
        TokenAuthService tokenAuthService = mock(TokenAuthService.class);
        OpenAiErrorResponseWriter errorResponseWriter = mock(OpenAiErrorResponseWriter.class);
        when(tokenAuthService.extractToken(any())).thenReturn(Optional.of("invalid-token"));
        when(tokenAuthService.validate("invalid-token", false, "203.0.113.8"))
                .thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED, "Invalid token"));
        ExposedTokenAuthFilter filter = new ExposedTokenAuthFilter(tokenAuthService, errorResponseWriter);
        FilterChain filterChain = mock(FilterChain.class);
        MockHttpServletRequest request = request("POST", "/v1/videos");
        request.addHeader("X-Forwarded-For", "203.0.113.8, 10.0.0.3");

        // 视频提交在控制器执行前必须完成 TokenAuth。
        filter.doFilter(request, new MockHttpServletResponse(), filterChain);

        verify(tokenAuthService).validate("invalid-token", false, "203.0.113.8");
        verify(errorResponseWriter).writeForException(any(), any(BusinessException.class));
        verify(filterChain, never()).doFilter(any(), any());
    }

    private MockHttpServletRequest request(String method, String path) {
        return new MockHttpServletRequest(method, path);
    }

    private static class ExposedTokenAuthFilter extends TokenAuthFilter {

        private ExposedTokenAuthFilter() {
            super(mock(TokenAuthService.class), mock(TokenContextFactory.class),
                    mock(OpenAiErrorResponseWriter.class), new ClientIpResolver());
        }

        private ExposedTokenAuthFilter(TokenAuthService tokenAuthService,
                                         OpenAiErrorResponseWriter errorResponseWriter) {
            super(tokenAuthService, mock(TokenContextFactory.class), errorResponseWriter, new ClientIpResolver());
        }

        private boolean shouldFilter(HttpServletRequest request) {
            return !shouldNotFilter(request);
        }
    }
}
