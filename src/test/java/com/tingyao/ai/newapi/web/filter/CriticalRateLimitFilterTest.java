package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.support.web.ClientIpResolver;

import com.tingyao.ai.newapi.domain.ratelimit.RouteRateLimitService;
import com.tingyao.ai.newapi.support.web.ApiRateLimitResponseWriter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CriticalRateLimitFilterTest {

    @Test
    void appliesCriticalLimitToBothPasswordResetRoutes() throws Exception {
        RouteRateLimitService rateLimitService = mock(RouteRateLimitService.class);
        ApiRateLimitResponseWriter responseWriter = mock(ApiRateLimitResponseWriter.class);
        when(rateLimitService.allowCritical("203.0.113.8")).thenReturn(true);
        CriticalRateLimitFilter filter = new CriticalRateLimitFilter(
                rateLimitService, responseWriter, new ClientIpResolver());
        FilterChain sendEmailChain = mock(FilterChain.class);
        FilterChain resetPasswordChain = mock(FilterChain.class);
        MockHttpServletRequest sendEmailRequest = request("GET", "/api/reset_password");
        MockHttpServletRequest resetPasswordRequest = request("POST", "/api/user/reset");
        MockHttpServletResponse sendEmailResponse = new MockHttpServletResponse();
        MockHttpServletResponse resetPasswordResponse = new MockHttpServletResponse();

        filter.doFilter(sendEmailRequest, sendEmailResponse, sendEmailChain);
        filter.doFilter(resetPasswordRequest, resetPasswordResponse, resetPasswordChain);

        verify(rateLimitService, times(2)).allowCritical("203.0.113.8");
        verify(sendEmailChain).doFilter(sendEmailRequest, sendEmailResponse);
        verify(resetPasswordChain).doFilter(resetPasswordRequest, resetPasswordResponse);
    }

    @Test
    void appliesCriticalLimitToOAuthStateAndEmailBinding() throws Exception {
        RouteRateLimitService rateLimitService = mock(RouteRateLimitService.class);
        ApiRateLimitResponseWriter responseWriter = mock(ApiRateLimitResponseWriter.class);
        when(rateLimitService.allowCritical("203.0.113.8")).thenReturn(true);
        CriticalRateLimitFilter filter = new CriticalRateLimitFilter(
                rateLimitService, responseWriter, new ClientIpResolver());
        FilterChain stateChain = mock(FilterChain.class);
        FilterChain bindChain = mock(FilterChain.class);
        MockHttpServletRequest stateRequest = request("GET", "/api/oauth/state");
        MockHttpServletRequest bindRequest = request("POST", "/api/oauth/email/bind");
        MockHttpServletResponse stateResponse = new MockHttpServletResponse();
        MockHttpServletResponse bindResponse = new MockHttpServletResponse();

        filter.doFilter(stateRequest, stateResponse, stateChain);
        filter.doFilter(bindRequest, bindResponse, bindChain);

        verify(rateLimitService, times(2)).allowCritical("203.0.113.8");
        verify(stateChain).doFilter(stateRequest, stateResponse);
        verify(bindChain).doFilter(bindRequest, bindResponse);
    }

    @Test
    void appliesCriticalLimitToBothWechatBindingContracts() throws Exception {
        RouteRateLimitService rateLimitService = mock(RouteRateLimitService.class);
        ApiRateLimitResponseWriter responseWriter = mock(ApiRateLimitResponseWriter.class);
        when(rateLimitService.allowCritical("203.0.113.8")).thenReturn(true);
        CriticalRateLimitFilter filter = new CriticalRateLimitFilter(
                rateLimitService, responseWriter, new ClientIpResolver());
        FilterChain postChain = mock(FilterChain.class);
        FilterChain getChain = mock(FilterChain.class);
        MockHttpServletRequest postRequest = request("POST", "/api/oauth/wechat/bind");
        MockHttpServletRequest getRequest = request("GET", "/api/oauth/wechat/bind");

        filter.doFilter(postRequest, new MockHttpServletResponse(), postChain);
        filter.doFilter(getRequest, new MockHttpServletResponse(), getChain);

        verify(rateLimitService, times(2)).allowCritical("203.0.113.8");
        verify(postChain).doFilter(org.mockito.ArgumentMatchers.eq(postRequest),
                org.mockito.ArgumentMatchers.any(MockHttpServletResponse.class));
        verify(getChain).doFilter(org.mockito.ArgumentMatchers.eq(getRequest),
                org.mockito.ArgumentMatchers.any(MockHttpServletResponse.class));
    }

    @Test
    void appliesCriticalLimitToSelfUpdateRoute() throws Exception {
        RouteRateLimitService rateLimitService = mock(RouteRateLimitService.class);
        ApiRateLimitResponseWriter responseWriter = mock(ApiRateLimitResponseWriter.class);
        when(rateLimitService.allowCritical("203.0.113.8")).thenReturn(true);
        CriticalRateLimitFilter filter = new CriticalRateLimitFilter(
                rateLimitService, responseWriter, new ClientIpResolver());
        FilterChain filterChain = mock(FilterChain.class);
        MockHttpServletRequest request = request("PUT", "/api/user/self");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(rateLimitService).allowCritical("203.0.113.8");
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void appliesCriticalLimitToRatioConfigRoute() throws Exception {
        RouteRateLimitService rateLimitService = mock(RouteRateLimitService.class);
        ApiRateLimitResponseWriter responseWriter = mock(ApiRateLimitResponseWriter.class);
        when(rateLimitService.allowCritical("203.0.113.8")).thenReturn(true);
        CriticalRateLimitFilter filter = new CriticalRateLimitFilter(
                rateLimitService, responseWriter, new ClientIpResolver());
        FilterChain filterChain = mock(FilterChain.class);
        MockHttpServletRequest request = request("GET", "/api/ratio_config");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(rateLimitService).allowCritical("203.0.113.8");
        verify(filterChain).doFilter(request, response);
    }

    private MockHttpServletRequest request(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr("203.0.113.8");
        return request;
    }
}
