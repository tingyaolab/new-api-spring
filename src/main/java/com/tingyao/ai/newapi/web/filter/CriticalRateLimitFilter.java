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
@Order(Ordered.HIGHEST_PRECEDENCE + 6)
public class CriticalRateLimitFilter extends OncePerRequestFilter {

    private final RouteRateLimitService routeRateLimitService;
    private final ApiRateLimitResponseWriter responseWriter;
    private final ClientIpResolver clientIpResolver;

    public CriticalRateLimitFilter(RouteRateLimitService routeRateLimitService,
                                   ApiRateLimitResponseWriter responseWriter,
                                   ClientIpResolver clientIpResolver) {
        this.routeRateLimitService = routeRateLimitService;
        this.responseWriter = responseWriter;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isCriticalRoute(request.getMethod(), request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!routeRateLimitService.allowCritical(clientIpResolver.resolve(request))) {
            responseWriter.writeTooManyRequests(response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean isCriticalRoute(String method, String path) {
        if ("POST".equalsIgnoreCase(method)) {
            return "/api/user/login".equals(path)
                    || "/api/user/login/2fa".equals(path)
                    || "/api/oauth/email/bind".equals(path)
                    || "/api/oauth/wechat/bind".equals(path)
                    || "/api/user/passkey/login/begin".equals(path)
                    || "/api/user/passkey/login/finish".equals(path)
                    || "/api/user/register".equals(path)
                    || "/api/user/reset".equals(path)
                    || "/api/user/topup".equals(path)
                    || "/api/user/topup/mock".equals(path)
                    || "/api/user/pay".equals(path)
                    || "/api/subscription/mock".equals(path)
                    || "/api/subscription/epay/pay".equals(path)
                    || "/api/subscription/balance/pay".equals(path)
                    || "/api/verify".equals(path)
                    || "/api/token/batch/keys".equals(path)
                    || isTokenKeyRoute(path)
                    || isChannelKeyRoute(path);
        }
        if ("GET".equalsIgnoreCase(method)) {
            return "/api/oauth/state".equals(path)
                    || "/api/oauth/wechat/bind".equals(path)
                    || isOAuthCallbackRoute(path)
                    || "/api/usage/token".equals(path)
                    || "/api/usage/token/".equals(path)
                    || "/api/log/token".equals(path)
                    || "/api/log/token/".equals(path)
                    || "/api/ratio_config".equals(path)
                    || "/api/reset_password".equals(path);
        }
        if ("PUT".equalsIgnoreCase(method)) {
            return "/api/user/self".equals(path);
        }
        return false;
    }

    private boolean isOAuthCallbackRoute(String path) {
        if (!path.startsWith("/api/oauth/")) {
            return false;
        }
        String suffix = path.substring("/api/oauth/".length());
        return !suffix.isEmpty() && !suffix.contains("/");
    }

    private boolean isTokenKeyRoute(String path) {
        return path.startsWith("/api/token/") && path.endsWith("/key");
    }

    private boolean isChannelKeyRoute(String path) {
        return path.startsWith("/api/channel/") && path.endsWith("/key");
    }
}
