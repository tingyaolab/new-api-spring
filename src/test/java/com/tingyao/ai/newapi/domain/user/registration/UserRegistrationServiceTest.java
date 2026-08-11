package com.tingyao.ai.newapi.domain.user.registration;

import com.tingyao.ai.newapi.bootstrap.config.RegistrationProperties;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.auth.email.EmailVerificationService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.token.management.TokenCommandService;
import com.tingyao.ai.newapi.domain.user.registration.model.RegistrationSettings;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.auth.RegisterRequest;
import com.tingyao.ai.newapi.web.dto.token.TokenCreateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserRegistrationServiceTest {

    private final Map<String, String> options = new HashMap<>();
    private UserRepository userRepository;
    private UserRegistrationPersistenceService persistenceService;
    private UserRegistrationSidebarService sidebarService;
    private UserRegistrationRewardService rewardService;
    private EmailVerificationService emailVerificationService;
    private TokenCommandService tokenCommandService;
    private RegistrationProperties registrationProperties;
    private UserRegistrationService userRegistrationService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        OptionService optionService = mock(OptionService.class);
        persistenceService = mock(UserRegistrationPersistenceService.class);
        sidebarService = mock(UserRegistrationSidebarService.class);
        rewardService = mock(UserRegistrationRewardService.class);
        emailVerificationService = mock(EmailVerificationService.class);
        tokenCommandService = mock(TokenCommandService.class);
        registrationProperties = new RegistrationProperties();

        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(optionService.getValue(anyString())).thenAnswer(invocation ->
                Optional.ofNullable(options.get(invocation.getArgument(0, String.class))));
        userRegistrationService = new UserRegistrationService(
                userRepository,
                optionService,
                persistenceService,
                sidebarService,
                rewardService,
                emailVerificationService,
                tokenCommandService,
                registrationProperties
        );
    }

    @Test
    void registerCreatesCommonUserThenRunsPostCommitEffects() {
        options.put("QuotaForNewUser", "100");
        options.put("QuotaForInviter", "300");
        options.put("QuotaForInvitee", "200");
        UserEntity inviter = new UserEntity();
        inviter.setId(9);
        UserEntity registeredUser = new UserEntity();
        registeredUser.setId(21);
        registeredUser.setUsername("alice");
        when(userRepository.findByAffiliateCode("ABCD")).thenReturn(Optional.of(inviter));
        when(persistenceService.createUser("alice", "password1", "", 9, 100)).thenReturn(registeredUser);

        userRegistrationService.register(request("  alice ", "password1", "ABCD"));

        verify(persistenceService).createUser("alice", "password1", "", 9, 100);
        verify(sidebarService).initializeDefaultSidebar(registeredUser);
        ArgumentCaptor<RegistrationSettings> settingsCaptor = ArgumentCaptor.forClass(RegistrationSettings.class);
        verify(rewardService).applyRewards(
                org.mockito.ArgumentMatchers.eq(registeredUser),
                org.mockito.ArgumentMatchers.eq(9),
                settingsCaptor.capture()
        );
        assertThat(settingsCaptor.getValue().getQuotaForInvitee()).isEqualTo(200);
        verify(tokenCommandService, never()).createToken(anyInt(), any(TokenCreateRequest.class));
    }

    @Test
    void registerCreatesConfiguredDefaultToken() {
        registrationProperties.setGenerateDefaultToken(true);
        options.put("DefaultUseAutoGroup", "true");
        UserEntity registeredUser = new UserEntity();
        registeredUser.setId(31);
        registeredUser.setUsername("alice");
        when(userRepository.findByAffiliateCode(anyString())).thenReturn(Optional.empty());
        when(persistenceService.createUser("alice", "password1", "", 0, 0)).thenReturn(registeredUser);

        userRegistrationService.register(request("alice", "password1", null));

        ArgumentCaptor<TokenCreateRequest> tokenCaptor = ArgumentCaptor.forClass(TokenCreateRequest.class);
        verify(tokenCommandService).createToken(org.mockito.ArgumentMatchers.eq(31), tokenCaptor.capture());
        TokenCreateRequest tokenRequest = tokenCaptor.getValue();
        assertThat(tokenRequest.getName()).isEqualTo("alice的初始令牌");
        assertThat(tokenRequest.getRemainQuota()).isEqualTo(500000);
        assertThat(tokenRequest.getUnlimitedQuota()).isTrue();
        assertThat(tokenRequest.getExpiredTime()).isEqualTo(-1L);
        assertThat(tokenRequest.getTokenGroup()).isEqualTo("auto");
    }

    @Test
    void registerRejectsInvalidEmailVerificationCode() {
        options.put("EmailVerificationEnabled", "true");
        RegisterRequest request = request("alice", "password1", null);
        request.setEmail("alice@example.com");
        request.setVerificationCode("123456");
        when(emailVerificationService.isVerificationCodeValid("alice@example.com", "123456")).thenReturn(false);

        assertThatThrownBy(() -> userRegistrationService.register(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Email verification code is invalid");

        verify(persistenceService, never()).createUser(anyString(), anyString(), anyString(), anyInt(), anyInt());
    }

    @Test
    void registerCreatesUserWhenEmailVerificationCodeIsValid() {
        options.put("EmailVerificationEnabled", "true");
        UserEntity registeredUser = new UserEntity();
        registeredUser.setId(22);
        registeredUser.setUsername("alice");
        RegisterRequest request = request("alice", "password1", null);
        request.setEmail(" Alice@Example.com ");
        request.setVerificationCode("a1b2c3");
        when(emailVerificationService.isVerificationCodeValid("alice@example.com", "a1b2c3")).thenReturn(true);
        when(userRepository.existsByEmailIncludingDeleted("alice@example.com")).thenReturn(false);
        when(userRepository.findByAffiliateCode(anyString())).thenReturn(Optional.empty());
        when(persistenceService.createUser("alice", "password1", "alice@example.com", 0, 0))
                .thenReturn(registeredUser);

        userRegistrationService.register(request);

        verify(persistenceService).createUser("alice", "password1", "alice@example.com", 0, 0);
    }

    private RegisterRequest request(String username, String password, String affiliateCode) {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setPassword(password);
        request.setAffiliateCode(affiliateCode);
        return request;
    }
}
