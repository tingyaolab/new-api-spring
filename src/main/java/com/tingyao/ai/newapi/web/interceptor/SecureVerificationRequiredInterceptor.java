package com.tingyao.ai.newapi.web.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.security.verification.SecureVerificationSessionService;
import com.tingyao.ai.newapi.domain.security.verification.VerificationSessionState;
import com.tingyao.ai.newapi.web.annotation.SecureVerificationRequired;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** 在控制器执行业务前复刻 Go SecureVerificationRequired 中间件。 */
@Component
public class SecureVerificationRequiredInterceptor implements HandlerInterceptor {

    private final SecureVerificationSessionService sessionService;
    private final ObjectMapper objectMapper;

    public SecureVerificationRequiredInterceptor(SecureVerificationSessionService sessionService,
                                                 ObjectMapper objectMapper) {
        this.sessionService = sessionService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if (!requiresVerification(handler)) {
            return true;
        }
        if (AuthContextHolder.get() == null || AuthContextHolder.get().getUserId() == null) {
            writeFailure(response, HttpServletResponse.SC_UNAUTHORIZED, "未登录", null);
            return false;
        }

        VerificationSessionState state = sessionService.readState(request);
        if (state == VerificationSessionState.VERIFIED) {
            return true;
        }
        if (state == VerificationSessionState.INVALID) {
            writeFailure(response, HttpServletResponse.SC_FORBIDDEN, "验证状态异常，请重新验证", "VERIFICATION_INVALID");
            return false;
        }
        if (state == VerificationSessionState.EXPIRED) {
            writeFailure(response, HttpServletResponse.SC_FORBIDDEN, "验证已过期，请重新验证", "VERIFICATION_EXPIRED");
            return false;
        }
        writeFailure(response, HttpServletResponse.SC_FORBIDDEN, "需要安全验证", "VERIFICATION_REQUIRED");
        return false;
    }

    private boolean requiresVerification(Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return false;
        }
        return AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), SecureVerificationRequired.class) != null
                || AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), SecureVerificationRequired.class) != null;
    }

    private void writeFailure(HttpServletResponse response, int status, String message, String code) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message);
        if (code != null) {
            body.put("code", code);
        }
        objectMapper.writeValue(response.getWriter(), body);
    }
}
