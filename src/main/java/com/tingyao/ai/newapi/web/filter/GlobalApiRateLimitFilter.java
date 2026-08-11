package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.domain.ratelimit.RouteRateLimitService;
import com.tingyao.ai.newapi.support.web.ApiRateLimitResponseWriter;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class GlobalApiRateLimitFilter extends OncePerRequestFilter {

    private final RouteRateLimitService routeRateLimitService;
    private final ApiRateLimitResponseWriter responseWriter;
    private final ClientIpResolver clientIpResolver;

    public GlobalApiRateLimitFilter(RouteRateLimitService routeRateLimitService,
                                    ApiRateLimitResponseWriter responseWriter,
                                    ClientIpResolver clientIpResolver) {
        this.routeRateLimitService = routeRateLimitService;
        this.responseWriter = responseWriter;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !"/api".equals(path)
                && !path.startsWith("/api/")
                && !"/dashboard".equals(path)
                && !path.startsWith("/dashboard/")
                && !"/v1/dashboard".equals(path)
                && !path.startsWith("/v1/dashboard/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!routeRateLimitService.allowGlobalApi(clientIpResolver.resolve(request))) {
            responseWriter.writeTooManyRequests(response);
            return;
        }
        filterChain.doFilter(request, response);
    }
}
