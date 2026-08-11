package com.tingyao.ai.newapi.domain.security.verification;

import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorBackupCodeEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.support.security.TotpCodeValidator;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TwoFactorVerificationServiceTest {

    @Test
    void shouldConsumeBackupCodeAndResetFailedStateAfterSuccessfulVerification() {
        TwoFactorRepository repository = mock(TwoFactorRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        Clock clock = Clock.fixed(Instant.ofEpochSecond(1_000L), ZoneOffset.UTC);
        TwoFactorEntity twoFactor = enabledTwoFactor();
        TwoFactorBackupCodeEntity backupCode = new TwoFactorBackupCodeEntity();
        backupCode.setId(8);
        backupCode.setCodeHash("hash");
        when(repository.listUnusedBackupCodes(7)).thenReturn(List.of(backupCode));
        when(passwordEncoder.matches("ABCD-1234", "hash")).thenReturn(true);
        when(repository.markBackupCodeUsed(eq(8), any())).thenReturn(true);
        when(repository.resetVerificationState(eq(5), any())).thenReturn(true);

        TwoFactorVerificationService service = new TwoFactorVerificationService(
                repository,
                new TotpCodeValidator(clock),
                passwordEncoder,
                clock
        );

        boolean verified = service.verify(twoFactor, "abcd1234");

        assertThat(verified).isTrue();
        verify(repository).markBackupCodeUsed(eq(8), any());
        verify(repository).resetVerificationState(eq(5), any());
    }

    @Test
    void shouldRejectLockedTwoFactorWithoutCheckingCode() {
        TwoFactorRepository repository = mock(TwoFactorRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        Clock clock = Clock.fixed(Instant.ofEpochSecond(1_000L), ZoneOffset.UTC);
        TwoFactorEntity twoFactor = enabledTwoFactor();
        twoFactor.setLockedUntil(java.time.LocalDateTime.ofInstant(Instant.ofEpochSecond(1_100L), ZoneOffset.UTC));

        boolean verified = new TwoFactorVerificationService(
                repository,
                new TotpCodeValidator(clock),
                passwordEncoder,
                clock
        ).verify(twoFactor, "123456");

        assertThat(verified).isFalse();
    }

    private TwoFactorEntity enabledTwoFactor() {
        TwoFactorEntity twoFactor = new TwoFactorEntity();
        twoFactor.setId(5);
        twoFactor.setUserId(7);
        twoFactor.setIsEnabled(true);
        twoFactor.setFailedAttempts(0);
        twoFactor.setSecret("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        return twoFactor;
    }
}
