package com.tingyao.ai.newapi.web.interceptor;

import com.tingyao.ai.newapi.bootstrap.config.JacksonConfig;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.security.verification.SecureVerificationSessionService;
import com.tingyao.ai.newapi.web.annotation.SecureVerificationRequired;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class SecureVerificationRequiredInterceptorTest {

    @AfterEach
    void clearAuthContext() {
        AuthContextHolder.clear();
    }

    @Test
    void shouldRejectProtectedOperationWhenVerificationIsMissing() throws Exception {
        SecureVerificationRequiredInterceptor interceptor = interceptor();
        AuthContextHolder.set(new AuthContext(7, "root", "Root", 100, 1, "default", false));
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(new MockHttpServletRequest(), response, protectedHandler());

        assertThat(allowed).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("VERIFICATION_REQUIRED");
    }

    @Test
    void shouldAllowProtectedOperationWithRecentTimestamp() throws Exception {
        SecureVerificationRequiredInterceptor interceptor = interceptor();
        AuthContextHolder.set(new AuthContext(7, "root", "Root", 100, 1, "default", false));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession().setAttribute(SecureVerificationSessionService.VERIFIED_AT_SESSION_KEY, 999L);

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), protectedHandler());

        assertThat(allowed).isTrue();
    }

    private SecureVerificationRequiredInterceptor interceptor() {
        Clock clock = Clock.fixed(Instant.ofEpochSecond(1_000L), ZoneOffset.UTC);
        return new SecureVerificationRequiredInterceptor(
                new SecureVerificationSessionService(clock),
                new JacksonConfig().objectMapper()
        );
    }

    private HandlerMethod protectedHandler() throws NoSuchMethodException {
        Method method = ProtectedHandler.class.getDeclaredMethod("handle");
        return new HandlerMethod(new ProtectedHandler(), method);
    }

    private static class ProtectedHandler {

        @SecureVerificationRequired
        public void handle() {
        }
    }
}
