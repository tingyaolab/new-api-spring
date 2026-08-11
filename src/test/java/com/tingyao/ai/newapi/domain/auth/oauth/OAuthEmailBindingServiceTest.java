package com.tingyao.ai.newapi.domain.auth.oauth;

import com.tingyao.ai.newapi.domain.auth.email.EmailVerificationService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OAuthEmailBindingServiceTest {

    @Test
    void invalidVerificationCodeDoesNotTouchPersistence() {
        EmailVerificationService verificationService = mock(EmailVerificationService.class);
        UserRepository userRepository = mock(UserRepository.class);
        when(verificationService.isVerificationCodeValid("alice@example.com", "bad")).thenReturn(false);
        OAuthEmailBindingService service = new OAuthEmailBindingService(verificationService, userRepository);

        var result = service.bind(7, " Alice@Example.COM ", "bad");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.USER_VERIFICATION_CODE_ERROR);
        verify(userRepository, never()).bindEmail(7, "alice@example.com");
    }

    @Test
    void normalizedEmailIsBoundAfterVerification() {
        EmailVerificationService verificationService = mock(EmailVerificationService.class);
        UserRepository userRepository = mock(UserRepository.class);
        when(verificationService.isVerificationCodeValid("alice@example.com", "a1b2c3")).thenReturn(true);
        when(userRepository.bindEmail(7, "alice@example.com")).thenReturn(true);
        OAuthEmailBindingService service = new OAuthEmailBindingService(verificationService, userRepository);

        var result = service.bind(7, " Alice@Example.COM ", "a1b2c3");

        assertThat(result.isSuccess()).isTrue();
        verify(userRepository).bindEmail(7, "alice@example.com");
    }

    @Test
    void emailConflictReturnsExistingI18nKey() {
        EmailVerificationService verificationService = mock(EmailVerificationService.class);
        UserRepository userRepository = mock(UserRepository.class);
        when(verificationService.isVerificationCodeValid("alice@example.com", "a1b2c3")).thenReturn(true);
        when(userRepository.bindEmail(7, "alice@example.com")).thenReturn(false);
        OAuthEmailBindingService service = new OAuthEmailBindingService(verificationService, userRepository);

        var result = service.bind(7, "alice@example.com", "a1b2c3");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.USER_EMAIL_ALREADY_TAKEN);
    }
}
