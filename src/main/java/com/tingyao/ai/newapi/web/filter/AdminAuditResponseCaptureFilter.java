package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.web.audit.AdminAuditResponseCapture;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Supplies the bounded response body required by the post-handler audit check.
 * The wrapper is installed before authentication and is harmless for read requests.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class AdminAuditResponseCaptureFilter extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Only MVC admin routes can reach the authorization interceptors.
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // The interceptor inspects this wrapper after the handler has written its response.
        filterChain.doFilter(request, new AdminAuditResponseCapture(response));
    }
}
