package com.tingyao.ai.newapi.domain.auth.email;

import com.tingyao.ai.newapi.domain.auth.email.model.EmailVerificationResult;
import com.tingyao.ai.newapi.domain.auth.verification.VerificationCodeStore;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailVerificationServiceTest {

    private final Map<String, String> options = new HashMap<>();
    private VerificationCodeStore codeStore;
    private EmailVerificationMailService mailService;
    private UserRepository userRepository;
    private EmailVerificationService emailVerificationService;

    @BeforeEach
    void setUp() {
        codeStore = mock(VerificationCodeStore.class);
        mailService = mock(EmailVerificationMailService.class);
        userRepository = mock(UserRepository.class);
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(options.get(invocation.getArgument(0, String.class))));
        emailVerificationService = new EmailVerificationService(codeStore, mailService, userRepository, optionService);
    }

    @Test
    void sendVerificationCodeNormalizesEmailStoresCodeThenUsesSmtpGateway() {
        when(codeStore.generateAndRegister("alice@example.com", 6, "v")).thenReturn("a1b2c3");

        EmailVerificationResult result = emailVerificationService.sendVerificationCode(" Alice@Example.COM ");

        assertThat(result.isSuccess()).isTrue();
        verify(codeStore).generateAndRegister("alice@example.com", 6, "v");
        verify(mailService).send("alice@example.com", "a1b2c3");
    }

    @Test
    void sendVerificationCodeRejectsConfiguredDomainOutsideWhitelist() {
        options.put("EmailDomainRestrictionEnabled", "true");
        options.put("EmailDomainWhitelist", "example.com");

        EmailVerificationResult result = emailVerificationService.sendVerificationCode("alice@invalid.com");

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("email domain name whitelist");
        verify(codeStore, never()).generateAndRegister(anyString(), org.mockito.ArgumentMatchers.anyInt(), anyString());
    }

    @Test
    void isVerificationCodeValidUsesNormalizedEmail() {
        when(codeStore.isCodeValid("alice@example.com", "a1b2c3", "v")).thenReturn(true);

        assertThat(emailVerificationService.isVerificationCodeValid(" Alice@Example.COM ", "a1b2c3")).isTrue();
    }
}
