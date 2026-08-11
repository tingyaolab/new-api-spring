package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.token.auth.TokenAuthService;
import com.tingyao.ai.newapi.domain.token.auth.ValidatedToken;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class TokenAuthReadOnlyFilter extends OncePerRequestFilter {

    private final TokenAuthService tokenAuthService;
    private final HandlerExceptionResolver handlerExceptionResolver;
    private final ClientIpResolver clientIpResolver;

    public TokenAuthReadOnlyFilter(TokenAuthService tokenAuthService,
                                   @Qualifier("handlerExceptionResolver")
                                   HandlerExceptionResolver handlerExceptionResolver,
                                   ClientIpResolver clientIpResolver) {
        this.tokenAuthService = tokenAuthService;
        this.handlerExceptionResolver = handlerExceptionResolver;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        return !isProtectedReadOnlyPath(requestUri);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            ValidatedToken validatedToken = tokenAuthService.validate(
                    tokenAuthService.extractToken(request).orElse(null),
                    true,
                    clientIpResolver.resolve(request)
            );
            TokenEntity tokenEntity = validatedToken.getTokenEntity();

            TokenContextHolder.set(new TokenContext(
                    tokenEntity.getId(),
                    tokenEntity.getUserId(),
                    tokenEntity.getName(),
                    tokenEntity.getRemainQuota(),
                    tokenEntity.getUsedQuota(),
                    Boolean.TRUE.equals(tokenEntity.getUnlimitedQuota()),
                    Boolean.TRUE.equals(tokenEntity.getModelLimitsEnabled()),
                    tokenEntity.getModelLimits(),
                    validatedToken.getUserEntity().getUserGroup(),
                    tokenEntity.getTokenGroup(),
                    Boolean.TRUE.equals(tokenEntity.getCrossGroupRetry()),
                    validatedToken.getSpecificChannelId(),
                    tokenEntity.getExpiredTime() == null ? -1L : tokenEntity.getExpiredTime(),
                    true
            ));

            filterChain.doFilter(request, response);
        } catch (Exception exception) {
            handlerExceptionResolver.resolveException(request, response, null, exception);
        } finally {
            TokenContextHolder.clear();
        }
    }

    private boolean isProtectedReadOnlyPath(String requestUri) {
        return "/api/usage/token/".equals(requestUri)
                || "/api/usage/token".equals(requestUri)
                || "/api/log/token".equals(requestUri)
                || "/api/log/token/".equals(requestUri);
    }
}
