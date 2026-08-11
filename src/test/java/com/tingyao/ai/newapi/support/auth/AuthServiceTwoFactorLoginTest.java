package com.tingyao.ai.newapi.support.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.model.PasswordLoginResult;
import com.tingyao.ai.newapi.web.dto.auth.LoginRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTwoFactorLoginTest {

    @Test
    void passwordLoginCreatesOnlyPendingSessionWhenTwoFactorIsEnabled() {
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        OptionService optionService = mock(OptionService.class);
        TwoFactorRepository twoFactorRepository = mock(TwoFactorRepository.class);
        UserEntity user = enabledUser();
        TwoFactorEntity twoFactor = new TwoFactorEntity();
        twoFactor.setIsEnabled(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.findByUsernameOrEmail("alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password1", "hash")).thenReturn(true);
        when(optionService.getValue("PasswordLoginEnabled")).thenReturn(Optional.empty());
        when(twoFactorRepository.findByUserId(7)).thenReturn(Optional.of(twoFactor));
        UserSessionService userSessionService = new UserSessionService();
        AuthService authService = new AuthService(
                userRepository,
                userSessionService,
                passwordEncoder,
                mock(AccessTokenGenerator.class),
                optionService,
                mock(AuthzService.class),
                new ObjectMapper(),
                twoFactorRepository
        );
        LoginRequest request = new LoginRequest();
        request.setUsername("alice");
        request.setPassword("password1");
        MockHttpServletRequest httpRequest = new MockHttpServletRequest();

        PasswordLoginResult result = authService.login(request, httpRequest);

        assertThat(result.isRequireTwoFactor()).isTrue();
        assertThat(userSessionService.readPendingUserId(httpRequest)).contains(7);
        assertThat(userSessionService.readUserId(httpRequest)).isEmpty();
        verify(userRepository, never()).updateLastLoginAt(org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyLong());
    }

    private UserEntity enabledUser() {
        UserEntity user = new UserEntity();
        user.setId(7);
        user.setUsername("alice");
        user.setPassword("hash");
        user.setStatus(AuthConstants.USER_STATUS_ENABLED);
        user.setRole(AuthConstants.ROLE_COMMON_USER);
        user.setUserGroup("default");
        return user;
    }
}
