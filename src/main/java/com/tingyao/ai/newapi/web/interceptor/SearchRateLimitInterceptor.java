package com.tingyao.ai.newapi.web.interceptor;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.ratelimit.RouteRateLimitService;
import com.tingyao.ai.newapi.support.web.ApiRateLimitResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

@Component
public class SearchRateLimitInterceptor implements HandlerInterceptor {

    private final RouteRateLimitService routeRateLimitService;
    private final ApiRateLimitResponseWriter responseWriter;

    public SearchRateLimitInterceptor(RouteRateLimitService routeRateLimitService,
                                      ApiRateLimitResponseWriter responseWriter) {
        this.routeRateLimitService = routeRateLimitService;
        this.responseWriter = responseWriter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if (!isSearchRoute(request.getMethod(), request.getRequestURI())) {
            return true;
        }

        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            responseWriter.writeUnauthorized(response);
            return false;
        }
        if (!routeRateLimitService.allowSearch(authContext.getUserId())) {
            responseWriter.writeTooManyRequests(response);
            return false;
        }
        return true;
    }

    private boolean isSearchRoute(String method, String path) {
        if (!"GET".equalsIgnoreCase(method)) {
            return false;
        }
        return "/api/token/search".equals(path)
                || "/api/log/self/search".equals(path);
    }
}
