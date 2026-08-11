package com.tingyao.ai.newapi.domain.auth.passwordreset;

import com.tingyao.ai.newapi.domain.auth.passwordreset.model.PasswordResetResult;
import com.tingyao.ai.newapi.domain.auth.verification.VerificationCodeStore;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordResetServiceTest {

    private VerificationCodeStore codeStore;
    private PasswordResetMailService mailService;
    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private PasswordResetService passwordResetService;

    @BeforeEach
    void setUp() {
        codeStore = mock(VerificationCodeStore.class);
        mailService = mock(PasswordResetMailService.class);
        userRepository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        passwordResetService = new PasswordResetService(
                codeStore,
                mailService,
                userRepository,
                passwordEncoder
        );
    }

    @Test
    void rejectsInvalidEmailWithI18nKey() {
        PasswordResetResult result = passwordResetService.sendResetEmail("invalid");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.COMMON_INVALID_PARAMS);
        verify(userRepository, never()).findActiveUsersByEmail(anyString());
    }

    @Test
    void hidesMissingEmailAndDoesNotIssueToken() {
        when(userRepository.findActiveUsersByEmail("missing@example.com")).thenReturn(List.of());

        PasswordResetResult result = passwordResetService.sendResetEmail(" Missing@Example.com ");

        assertThat(result.isSuccess()).isTrue();
        verify(codeStore, never()).generateAndRegister(anyString(), org.mockito.ArgumentMatchers.anyInt(), anyString());
        verify(mailService, never()).send(anyString(), anyString());
    }

    @Test
    void issuesFullUuidTokenAndSendsEmailForUniqueUser() {
        when(userRepository.findActiveUsersByEmail("alice@example.com")).thenReturn(List.of(user(7)));
        when(codeStore.generateAndRegister("alice@example.com", 0, "r"))
                .thenReturn("0123456789abcdef0123456789abcdef");

        PasswordResetResult result = passwordResetService.sendResetEmail("Alice@Example.com");

        assertThat(result.isSuccess()).isTrue();
        verify(mailService).send("alice@example.com", "0123456789abcdef0123456789abcdef");
    }

    @Test
    void validResetUpdatesPasswordThenDeletesToken() {
        String token = "0123456789abcdef0123456789abcdef";
        when(codeStore.isCodeValid("alice@example.com", token, "r")).thenReturn(true);
        when(userRepository.findActiveUsersByEmail("alice@example.com")).thenReturn(List.of(user(7)));
        when(codeStore.generateCode(12)).thenReturn("a1b2c3d4e5f6");
        when(passwordEncoder.encode("a1b2c3d4e5f6")).thenReturn("bcrypt-hash");

        PasswordResetResult result = passwordResetService.resetPassword(" Alice@Example.com ", token);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getPassword()).isEqualTo("a1b2c3d4e5f6");
        verify(userRepository).updatePassword(7, "bcrypt-hash");
        verify(codeStore).delete("alice@example.com", "r");
    }

    @Test
    void invalidOrAmbiguousUserKeepsTokenAndReturnsInvalidLink() {
        String token = "reset-token";
        when(codeStore.isCodeValid("legacy@example.com", token, "r")).thenReturn(true);
        when(userRepository.findActiveUsersByEmail("legacy@example.com"))
                .thenReturn(List.of(user(7), user(8)));

        PasswordResetResult result = passwordResetService.resetPassword("legacy@example.com", token);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.USER_PASSWORD_RESET_LINK_INVALID);
        verify(userRepository, never()).updatePassword(org.mockito.ArgumentMatchers.anyInt(), anyString());
        verify(codeStore, never()).delete(anyString(), anyString());
    }

    @Test
    void persistenceFailureKeepsTokenAndReturnsLocalizedOperationFailure() {
        String token = "reset-token";
        when(codeStore.isCodeValid("alice@example.com", token, "r")).thenReturn(true);
        when(userRepository.findActiveUsersByEmail("alice@example.com")).thenReturn(List.of(user(7)));
        when(codeStore.generateCode(12)).thenReturn("a1b2c3d4e5f6");
        when(passwordEncoder.encode("a1b2c3d4e5f6")).thenReturn("bcrypt-hash");
        org.mockito.Mockito.doThrow(new IllegalStateException("database unavailable"))
                .when(userRepository).updatePassword(7, "bcrypt-hash");

        PasswordResetResult result = passwordResetService.resetPassword("alice@example.com", token);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.COMMON_OPERATION_FAILED);
        verify(codeStore, never()).delete(anyString(), anyString());
    }

    private UserEntity user(int userId) {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(userId);
        return userEntity;
    }
}
