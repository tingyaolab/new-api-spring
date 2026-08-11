package com.tingyao.ai.newapi.web.config;

import com.tingyao.ai.newapi.web.interceptor.AdminAuthInterceptor;
import com.tingyao.ai.newapi.web.interceptor.RequirePermissionInterceptor;
import com.tingyao.ai.newapi.web.interceptor.RootAuthInterceptor;
import com.tingyao.ai.newapi.web.interceptor.SearchRateLimitInterceptor;
import com.tingyao.ai.newapi.web.interceptor.SecureVerificationRequiredInterceptor;
import com.tingyao.ai.newapi.web.interceptor.TurnstileCheckInterceptor;
import com.tingyao.ai.newapi.web.interceptor.UserAuthInterceptor;
import com.tingyao.ai.newapi.web.interceptor.HeaderNavModuleAuthInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final RootAuthInterceptor rootAuthInterceptor;
    private final AdminAuthInterceptor adminAuthInterceptor;
    private final UserAuthInterceptor userAuthInterceptor;
    private final RequirePermissionInterceptor requirePermissionInterceptor;
    private final SearchRateLimitInterceptor searchRateLimitInterceptor;
    private final TurnstileCheckInterceptor turnstileCheckInterceptor;
    private final SecureVerificationRequiredInterceptor secureVerificationRequiredInterceptor;
    private final HeaderNavModuleAuthInterceptor headerNavModuleAuthInterceptor;

    public WebMvcConfig(RootAuthInterceptor rootAuthInterceptor,
                        AdminAuthInterceptor adminAuthInterceptor,
                        UserAuthInterceptor userAuthInterceptor,
                        RequirePermissionInterceptor requirePermissionInterceptor,
                        SearchRateLimitInterceptor searchRateLimitInterceptor,
                        TurnstileCheckInterceptor turnstileCheckInterceptor,
                        SecureVerificationRequiredInterceptor secureVerificationRequiredInterceptor,
                        HeaderNavModuleAuthInterceptor headerNavModuleAuthInterceptor) {
        this.rootAuthInterceptor = rootAuthInterceptor;
        this.adminAuthInterceptor = adminAuthInterceptor;
        this.userAuthInterceptor = userAuthInterceptor;
        this.requirePermissionInterceptor = requirePermissionInterceptor;
        this.searchRateLimitInterceptor = searchRateLimitInterceptor;
        this.turnstileCheckInterceptor = turnstileCheckInterceptor;
        this.secureVerificationRequiredInterceptor = secureVerificationRequiredInterceptor;
        this.headerNavModuleAuthInterceptor = headerNavModuleAuthInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(headerNavModuleAuthInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(rootAuthInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(adminAuthInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(userAuthInterceptor).addPathPatterns("/api/**", "/pg/**");
        registry.addInterceptor(requirePermissionInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(searchRateLimitInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(turnstileCheckInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(secureVerificationRequiredInterceptor).addPathPatterns("/api/**");
    }
}
