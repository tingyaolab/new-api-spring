package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnonymousRequestBodyLimitFilterTest {

    @Test
    void shouldReplayAcceptedLoginBodyToMvcHandler() throws Exception {
        NewApiProperties properties = new NewApiProperties();
        properties.getSecurity().setAnonymousRequestBodyLimitKb(1);
        AnonymousRequestBodyLimitFilter filter = new AnonymousRequestBodyLimitFilter(properties);
        MockHttpServletRequest request = request("login-body");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        org.mockito.ArgumentCaptor<ServletRequest> requestCaptor = org.mockito.ArgumentCaptor.forClass(ServletRequest.class);
        verify(filterChain).doFilter(requestCaptor.capture(), any());
        byte[] replayedBody = requestCaptor.getValue().getInputStream().readAllBytes();
        assertThat(new String(replayedBody, StandardCharsets.UTF_8)).isEqualTo("login-body");
    }

    @Test
    void shouldReplayAcceptedPasswordResetBodyToMvcHandler() throws Exception {
        NewApiProperties properties = new NewApiProperties();
        properties.getSecurity().setAnonymousRequestBodyLimitKb(1);
        AnonymousRequestBodyLimitFilter filter = new AnonymousRequestBodyLimitFilter(properties);
        MockHttpServletRequest request = request("/api/user/reset", "reset-body");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        org.mockito.ArgumentCaptor<ServletRequest> requestCaptor = org.mockito.ArgumentCaptor.forClass(ServletRequest.class);
        verify(filterChain).doFilter(requestCaptor.capture(), any());
        byte[] replayedBody = requestCaptor.getValue().getInputStream().readAllBytes();
        assertThat(new String(replayedBody, StandardCharsets.UTF_8)).isEqualTo("reset-body");
    }

    @Test
    void shouldRejectOversizedAnonymousLoginBodyBeforeHandler() throws Exception {
        NewApiProperties properties = new NewApiProperties();
        properties.getSecurity().setAnonymousRequestBodyLimitKb(1);
        AnonymousRequestBodyLimitFilter filter = new AnonymousRequestBodyLimitFilter(properties);
        MockHttpServletRequest request = request("x".repeat(1025));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(413);
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void shouldRestoreGoDefaultLimitWhenConfiguredValueIsNegative() throws Exception {
        NewApiProperties properties = new NewApiProperties();
        properties.getSecurity().setAnonymousRequestBodyLimitKb(-1);
        AnonymousRequestBodyLimitFilter filter = new AnonymousRequestBodyLimitFilter(properties);
        MockHttpServletRequest request = request("x".repeat(512 * 1024 + 1));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, mock(FilterChain.class));

        assertThat(response.getStatus()).isEqualTo(413);
    }

    private MockHttpServletRequest request(String body) {
        return request("/api/user/login", body);
    }

    private MockHttpServletRequest request(String path, String body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }
}
