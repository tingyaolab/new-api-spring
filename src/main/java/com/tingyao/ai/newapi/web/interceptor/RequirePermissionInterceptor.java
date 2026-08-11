package com.tingyao.ai.newapi.web.interceptor;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import com.tingyao.ai.newapi.web.annotation.RequirePermission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RequirePermissionInterceptor implements HandlerInterceptor {

    private final AuthzService authzService;

    public RequirePermissionInterceptor(AuthzService authzService) {
        this.authzService = authzService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        RequirePermission requirePermission = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(),
                RequirePermission.class
        );
        if (requirePermission == null) {
            requirePermission = AnnotatedElementUtils.findMergedAnnotation(
                    handlerMethod.getBeanType(),
                    RequirePermission.class
            );
        }
        if (requirePermission == null) {
            return true;
        }

        AuthContext authContext = AuthContextHolder.get();
        if (!authzService.can(authContext, requirePermission.value())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Permission denied");
        }
        return true;
    }
}
