package com.tingyao.ai.newapi.web.interceptor;

import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.domain.log.audit.AdminAuditService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import org.springframework.stereotype.Component;

import java.lang.annotation.Annotation;

@Component
public class AdminAuthInterceptor extends AbstractAuthInterceptor {

    public AdminAuthInterceptor(AuthService authService,
                                AdminAuditService adminAuditService) {
        super(authService, adminAuditService);
    }

    @Override
    protected int minRole() {
        return AuthConstants.ROLE_ADMIN_USER;
    }

    @Override
    protected Class<? extends Annotation> annotationType() {
        return AdminAuth.class;
    }
}
