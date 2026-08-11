package com.tingyao.ai.newapi.domain.security.verification;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class SecureVerificationSessionServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.ofEpochSecond(1_000L), ZoneOffset.UTC);

    @Test
    void shouldAcceptRecentTimestampWithoutCheckingVerificationMethod() {
        SecureVerificationSessionService service = new SecureVerificationSessionService(CLOCK);
        MockHttpServletRequest request = requestWithSession();
        request.getSession().setAttribute(SecureVerificationSessionService.VERIFIED_AT_SESSION_KEY, 701L);
        request.getSession().setAttribute(SecureVerificationSessionService.VERIFIED_METHOD_SESSION_KEY, "unknown-method");

        VerificationSessionState state = service.readState(request);

        assertThat(state).isEqualTo(VerificationSessionState.VERIFIED);
    }

    @Test
    void shouldClearExpiredAndInvalidVerificationState() {
        SecureVerificationSessionService service = new SecureVerificationSessionService(CLOCK);
        MockHttpServletRequest expiredRequest = requestWithSession();
        expiredRequest.getSession().setAttribute(SecureVerificationSessionService.VERIFIED_AT_SESSION_KEY, 700L);
        expiredRequest.getSession().setAttribute(SecureVerificationSessionService.VERIFIED_METHOD_SESSION_KEY, "2fa");

        assertThat(service.readState(expiredRequest)).isEqualTo(VerificationSessionState.EXPIRED);
        assertThat(expiredRequest.getSession().getAttribute(SecureVerificationSessionService.VERIFIED_AT_SESSION_KEY)).isNull();

        MockHttpServletRequest invalidRequest = requestWithSession();
        invalidRequest.getSession().setAttribute(SecureVerificationSessionService.VERIFIED_AT_SESSION_KEY, "1000");
        invalidRequest.getSession().setAttribute(SecureVerificationSessionService.VERIFIED_METHOD_SESSION_KEY, "2fa");

        assertThat(service.readState(invalidRequest)).isEqualTo(VerificationSessionState.INVALID);
        assertThat(invalidRequest.getSession().getAttribute(SecureVerificationSessionService.VERIFIED_METHOD_SESSION_KEY)).isNull();
    }

    @Test
    void shouldConsumePasskeyReadyMarkerOnlyOnce() {
        SecureVerificationSessionService service = new SecureVerificationSessionService(CLOCK);
        MockHttpServletRequest request = requestWithSession();
        request.getSession().setAttribute(SecureVerificationSessionService.PASSKEY_READY_AT_SESSION_KEY, 950L);

        assertThat(service.consumePasskeyReady(request)).isTrue();
        assertThat(service.consumePasskeyReady(request)).isFalse();
    }

    private MockHttpServletRequest requestWithSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(new MockHttpSession());
        return request;
    }
}
