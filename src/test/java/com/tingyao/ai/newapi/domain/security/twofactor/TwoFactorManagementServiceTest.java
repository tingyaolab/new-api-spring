package com.tingyao.ai.newapi.domain.security.twofactor;

import com.tingyao.ai.newapi.domain.log.audit.UserSecurityAuditService;
import com.tingyao.ai.newapi.domain.security.verification.TwoFactorVerificationService;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.security.TotpCodeValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TwoFactorManagementServiceTest {

    private TwoFactorRepository repository;
    private UserRepository userRepository;
    private TwoFactorCredentialGenerator generator;
    private TwoFactorVerificationService verificationService;
    private TotpCodeValidator totpCodeValidator;
    private PasswordEncoder passwordEncoder;
    private UserSecurityAuditService auditService;
    private TwoFactorManagementService service;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        repository = mock(TwoFactorRepository.class);
        userRepository = mock(UserRepository.class);
        generator = mock(TwoFactorCredentialGenerator.class);
        verificationService = mock(TwoFactorVerificationService.class);
        totpCodeValidator = mock(TotpCodeValidator.class);
        passwordEncoder = mock(PasswordEncoder.class);
        auditService = mock(UserSecurityAuditService.class);
        user = new UserEntity();
        user.setId(7);
        user.setUsername("alice");
        when(userRepository.findById(7)).thenReturn(Optional.of(user));
        service = new TwoFactorManagementService(
                repository,
                userRepository,
                generator,
                verificationService,
                totpCodeValidator,
                passwordEncoder,
                auditService,
                Clock.fixed(Instant.parse("2026-07-26T12:00:00Z"), ZoneOffset.UTC)
        );
    }

    @Test
    void setupReplacesDisabledConfigurationAndStoresFourHashedBackupCodes() {
        TwoFactorEntity existing = new TwoFactorEntity();
        existing.setIsEnabled(false);
        when(repository.findByUserId(7)).thenReturn(Optional.of(existing));
        when(generator.generateSecret()).thenReturn("SECRET");
        when(generator.generateBackupCodes()).thenReturn(List.of("AAAA-1111", "BBBB-2222", "CCCC-3333", "DDDD-4444"));
        when(generator.buildQrCodeData("SECRET", "alice")).thenReturn("otpauth://value");
        when(passwordEncoder.encode(any())).thenAnswer(invocation -> "hash:" + invocation.getArgument(0));
        MockHttpServletRequest request = new MockHttpServletRequest();

        var result = service.setup(7, request);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData().getBackupCodes()).hasSize(4);
        verify(repository).hardDeleteConfiguration(7);
        verify(repository).insert(any(TwoFactorEntity.class));
        verify(repository).replaceBackupCodes(eq(7), eq(List.of(
                "hash:AAAA-1111", "hash:BBBB-2222", "hash:CCCC-3333", "hash:DDDD-4444"
        )), any());
        verify(auditService).recordTwoFactorSetup(user, request);
    }

    @Test
    void disableAcceptsVerifiedBackupCodeAndHardDeletesConfiguration() {
        TwoFactorEntity twoFactor = new TwoFactorEntity();
        twoFactor.setUserId(7);
        twoFactor.setIsEnabled(true);
        when(repository.findByUserId(7)).thenReturn(Optional.of(twoFactor));
        when(verificationService.verify(twoFactor, "ABCD-1234")).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest();

        var result = service.disable(7, "ABCD-1234", request);

        assertThat(result.isSuccess()).isTrue();
        verify(repository).hardDeleteConfiguration(7);
        verify(auditService).recordTwoFactorDisabled(user, request);
    }
}
