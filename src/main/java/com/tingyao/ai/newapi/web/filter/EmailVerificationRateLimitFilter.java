package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.domain.ratelimit.EmailVerificationRateLimitService;
import com.tingyao.ai.newapi.domain.ratelimit.model.EmailVerificationRateLimitResult;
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

/** 对公开邮箱验证码接口应用 Go 的专属发送频控。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 8)
public class EmailVerificationRateLimitFilter extends OncePerRequestFilter {

    private final EmailVerificationRateLimitService emailVerificationRateLimitService;
    private final ApiRateLimitResponseWriter responseWriter;
    private final ClientIpResolver clientIpResolver;

    public EmailVerificationRateLimitFilter(EmailVerificationRateLimitService emailVerificationRateLimitService,
                                            ApiRateLimitResponseWriter responseWriter,
                                            ClientIpResolver clientIpResolver) {
        this.emailVerificationRateLimitService = emailVerificationRateLimitService;
        this.responseWriter = responseWriter;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"GET".equalsIgnoreCase(request.getMethod())
                || !"/api/verification".equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        EmailVerificationRateLimitResult result = emailVerificationRateLimitService.tryAcquire(
                clientIpResolver.resolve(request));
        if (result.isAllowed()) {
            filterChain.doFilter(request, response);
            return;
        }

        String message = result.getWaitSeconds() > 0
                ? "发送过于频繁，请等待 " + result.getWaitSeconds() + " 秒后再试"
                : "发送过于频繁，请稍后再试";
        responseWriter.writeTooManyRequests(response, message);
    }
}
