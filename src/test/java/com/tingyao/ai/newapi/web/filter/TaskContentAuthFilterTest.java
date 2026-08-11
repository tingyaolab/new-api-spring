package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.auth.TaskContentAuthenticationService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaskContentAuthFilterTest {

    @Test
    void filtersOnlyVideoContentProxyRoute() {
        ExposedTaskContentAuthFilter filter = new ExposedTaskContentAuthFilter();

        assertThat(filter.shouldFilter(request("GET", "/v1/videos/task_abc/content"))).isTrue();
        assertThat(filter.shouldFilter(request("GET", "/v1/videos/task_abc"))).isFalse();
        assertThat(filter.shouldFilter(request("GET", "/v1/videos/task_abc/content/extra"))).isFalse();
        assertThat(filter.shouldFilter(request("POST", "/v1/videos/task_abc/content"))).isFalse();
    }

    @Test
    void exposesAuthenticatedUserIdOnlyDuringContentProxyRequest() throws Exception {
        TaskContentAuthenticationService authenticationService = mock(TaskContentAuthenticationService.class);
        when(authenticationService.authenticate(org.mockito.ArgumentMatchers.any())).thenReturn(7);
        TaskContentAuthFilter filter = new TaskContentAuthFilter(authenticationService,
                mock(OpenAiErrorResponseWriter.class));
        MockHttpServletRequest request = request("GET", "/v1/videos/task_abc/content");
        AtomicReference<Object> downstreamUserId = new AtomicReference<>();
        FilterChain filterChain = (servletRequest, servletResponse) ->
                downstreamUserId.set(servletRequest.getAttribute(TaskContentAuthFilter.USER_ID_ATTRIBUTE));

        // 下游控制器只应在当前请求期间看到经过认证的用户 ID。
        filter.doFilter(request, new MockHttpServletResponse(), filterChain);

        assertThat(downstreamUserId.get()).isEqualTo(7);
        assertThat(request.getAttribute(TaskContentAuthFilter.USER_ID_ATTRIBUTE)).isNull();
    }

    private MockHttpServletRequest request(String method, String path) {
        return new MockHttpServletRequest(method, path);
    }

    private static class ExposedTaskContentAuthFilter extends TaskContentAuthFilter {

        private ExposedTaskContentAuthFilter() {
            super(mock(TaskContentAuthenticationService.class), mock(OpenAiErrorResponseWriter.class));
        }

        private boolean shouldFilter(HttpServletRequest request) {
            return !shouldNotFilter(request);
        }
    }
}
