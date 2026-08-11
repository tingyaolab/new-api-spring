package com.tingyao.ai.newapi.domain.security.turnstile;

import com.tingyao.ai.newapi.support.web.ClientIpResolver;

import com.tingyao.ai.newapi.domain.option.OptionService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TurnstileVerificationServiceTest {

    @Test
    void shouldSkipRemoteVerificationWhenDisabled() {
        OptionService optionService = mock(OptionService.class);
        TurnstileVerificationClient verificationClient = mock(TurnstileVerificationClient.class);
        when(optionService.getValue("TurnstileCheckEnabled")).thenReturn(Optional.of("false"));

        TurnstileVerificationResult result = new TurnstileVerificationService(
                optionService, verificationClient, new ClientIpResolver())
                .verify(new MockHttpServletRequest());

        assertThat(result.isSuccess()).isTrue();
        verify(verificationClient, never()).verify(anyString(), anyString(), anyString());
    }

    @Test
    void shouldReadTokenOnlyFromQueryParameterAndRememberSuccessfulSession() {
        OptionService optionService = mock(OptionService.class);
        TurnstileVerificationClient verificationClient = mock(TurnstileVerificationClient.class);
        when(optionService.getValue("TurnstileCheckEnabled")).thenReturn(Optional.of("true"));
        when(optionService.getValue("TurnstileSecretKey")).thenReturn(Optional.of("secret"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.8, 10.0.0.3");
        request.setParameter("turnstile", "query-token");
        when(verificationClient.verify("secret", "query-token", "203.0.113.8")).thenReturn(true);
        TurnstileVerificationService service = new TurnstileVerificationService(
                optionService, verificationClient, new ClientIpResolver());

        TurnstileVerificationResult firstResult = service.verify(request);
        TurnstileVerificationResult secondResult = service.verify(request);

        assertThat(firstResult.isSuccess()).isTrue();
        assertThat(secondResult.isSuccess()).isTrue();
        assertThat(request.getSession(false).getAttribute("turnstile")).isEqualTo(true);
        verify(verificationClient).verify("secret", "query-token", "203.0.113.8");
    }

    @Test
    void shouldRejectMissingQueryTokenEvenWhenSameHeaderExists() {
        OptionService optionService = mock(OptionService.class);
        TurnstileVerificationClient verificationClient = mock(TurnstileVerificationClient.class);
        when(optionService.getValue("TurnstileCheckEnabled")).thenReturn(Optional.of("true"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("turnstile", "header-token");
        request.setSession(new MockHttpSession());

        TurnstileVerificationResult result = new TurnstileVerificationService(
                optionService, verificationClient, new ClientIpResolver())
                .verify(request);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).isEqualTo("Turnstile token 为空");
        verify(verificationClient, never()).verify(anyString(), anyString(), anyString());
    }

    @Test
    void shouldExposeRemoteFailureMessageLikeGoMiddleware() {
        OptionService optionService = mock(OptionService.class);
        TurnstileVerificationClient verificationClient = mock(TurnstileVerificationClient.class);
        when(optionService.getValue("TurnstileCheckEnabled")).thenReturn(Optional.of("true"));
        when(optionService.getValue("TurnstileSecretKey")).thenReturn(Optional.of("secret"));
        when(verificationClient.verify("secret", "query-token", "127.0.0.1"))
                .thenThrow(new IllegalStateException("Remote verification unavailable"));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.setParameter("turnstile", "query-token");

        TurnstileVerificationResult result = new TurnstileVerificationService(
                optionService, verificationClient, new ClientIpResolver())
                .verify(request);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).isEqualTo("Remote verification unavailable");
    }
}
