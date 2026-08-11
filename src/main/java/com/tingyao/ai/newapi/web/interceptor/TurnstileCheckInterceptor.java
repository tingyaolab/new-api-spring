package com.tingyao.ai.newapi.web.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.security.turnstile.TurnstileVerificationResult;
import com.tingyao.ai.newapi.domain.security.turnstile.TurnstileVerificationService;
import com.tingyao.ai.newapi.web.annotation.TurnstileCheck;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

/** 将 TurnstileCheck 放在认证之后、控制器之前执行。 */
@Component
public class TurnstileCheckInterceptor implements HandlerInterceptor {

    private final TurnstileVerificationService verificationService;
    private final ObjectMapper objectMapper;

    public TurnstileCheckInterceptor(TurnstileVerificationService verificationService,
                                     ObjectMapper objectMapper) {
        this.verificationService = verificationService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if (!requiresTurnstileCheck(handler)) {
            return true;
        }
        TurnstileVerificationResult result = verificationService.verify(request);
        if (result.isSuccess()) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getWriter(), ApiResponse.failure(result.getMessage(), RequestContextHolder.getRequestId()));
        return false;
    }

    private boolean requiresTurnstileCheck(Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return false;
        }
        return AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), TurnstileCheck.class) != null
                || AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), TurnstileCheck.class) != null;
    }
}
