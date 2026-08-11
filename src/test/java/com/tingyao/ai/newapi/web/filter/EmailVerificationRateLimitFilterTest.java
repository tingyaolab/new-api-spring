package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.support.web.ClientIpResolver;

import com.tingyao.ai.newapi.domain.ratelimit.EmailVerificationRateLimitService;
import com.tingyao.ai.newapi.domain.ratelimit.model.EmailVerificationRateLimitResult;
import com.tingyao.ai.newapi.support.web.ApiRateLimitResponseWriter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailVerificationRateLimitFilterTest {

    @Test
    void rejectsLimitedVerificationRequestWithRedisWaitMessage() throws Exception {
        EmailVerificationRateLimitService service = mock(EmailVerificationRateLimitService.class);
        ApiRateLimitResponseWriter responseWriter = mock(ApiRateLimitResponseWriter.class);
        when(service.tryAcquire("203.0.113.8")).thenReturn(EmailVerificationRateLimitResult.rejected(12));
        EmailVerificationRateLimitFilter filter = new EmailVerificationRateLimitFilter(
                service, responseWriter, new ClientIpResolver());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/verification");
        request.setRemoteAddr("203.0.113.8");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        filter.doFilter(request, response, filterChain);

        verify(responseWriter).writeTooManyRequests(response, "发送过于频繁，请等待 12 秒后再试");
        verify(filterChain, never()).doFilter(request, response);
    }
}
