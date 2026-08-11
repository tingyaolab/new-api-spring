package com.tingyao.ai.newapi.web.filter.stats;

import com.tingyao.ai.newapi.support.status.HttpConnectionStats;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** 复现 Go StatsMiddleware 的活跃连接计数范围。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class HttpConnectionStatsFilter extends OncePerRequestFilter {

    private final HttpConnectionStats httpConnectionStats;

    public HttpConnectionStatsFilter(HttpConnectionStats httpConnectionStats) {
        this.httpConnectionStats = httpConnectionStats;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // Go 在挂载 StatsMiddleware 前已注册 API 和旧 Dashboard 路由。
        return isPathOrChild(path, "/api")
                || isPathOrChild(path, "/dashboard")
                || isPathOrChild(path, "/v1/dashboard")
                || isPathOrChild(path, "/health")
                || isPathOrChild(path, "/debug");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        HttpConnectionStatsAsyncListener asyncListener =
                new HttpConnectionStatsAsyncListener(httpConnectionStats);
        boolean asyncListenerRegistered = false;
        httpConnectionStats.connectionOpened();
        try {
            filterChain.doFilter(request, response);
            if (request.isAsyncStarted()) {
                request.getAsyncContext().addListener(asyncListener);
                asyncListenerRegistered = true;
            }
        } finally {
            if (!asyncListenerRegistered) {
                asyncListener.release();
            }
        }
    }

    private boolean isPathOrChild(String requestPath, String rootPath) {
        return rootPath.equals(requestPath) || requestPath.startsWith(rootPath + "/");
    }
}
