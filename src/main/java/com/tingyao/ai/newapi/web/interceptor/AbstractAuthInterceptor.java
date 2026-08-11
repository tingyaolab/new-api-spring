package com.tingyao.ai.newapi.web.interceptor;

import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.log.audit.AdminAuditService;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.lang.Nullable;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.lang.annotation.Annotation;

public abstract class AbstractAuthInterceptor implements HandlerInterceptor {

    private final AuthService authService;
    private final AdminAuditService adminAuditService;

    protected AbstractAuthInterceptor(AuthService authService,
                                      AdminAuditService adminAuditService) {
        this.authService = authService;
        this.adminAuditService = adminAuditService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!requiresAuthentication(handler)) {
            return true;
        }

        authService.authenticate(request, response, minRole());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler,
                                @Nullable Exception exception) {
        if (requiresAuthentication(handler)) {
            // The authenticated context remains available until the audit record is complete.
            if (minRole() >= AuthConstants.ROLE_ADMIN_USER) {
                adminAuditService.recordFallback(request, response, AuthContextHolder.get());
            }
            AuthContextHolder.clear();
        }
    }

    protected abstract int minRole();

    protected abstract Class<? extends Annotation> annotationType();

    protected boolean requiresAuthentication(Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return false;
        }

        return AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), annotationType()) != null
                || AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), annotationType()) != null;
    }
}
