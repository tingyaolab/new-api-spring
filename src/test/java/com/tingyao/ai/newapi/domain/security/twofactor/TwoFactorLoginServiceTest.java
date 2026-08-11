package com.tingyao.ai.newapi.domain.security.twofactor;

import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.auth.UserSessionService;
import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TwoFactorLoginServiceTest {

    @Test
    void successfulVerificationClearsPendingSessionAndCompletesLogin() {
        UserSessionService sessionService = new UserSessionService();
        UserRepository userRepository = mock(UserRepository.class);
        TwoFactorRepository twoFactorRepository = mock(TwoFactorRepository.class);
        TwoFactorManagementService managementService = mock(TwoFactorManagementService.class);
        AuthService authService = mock(AuthService.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        UserEntity user = new UserEntity();
        user.setId(7);
        user.setUsername("alice");
        sessionService.writePendingLoginSession(request, user);
        TwoFactorEntity twoFactor = new TwoFactorEntity();
        twoFactor.setIsEnabled(true);
        CurrentUserView currentUser = new CurrentUserView(7, "alice", "Alice", 1, 1, "default", false);
        when(userRepository.findById(7)).thenReturn(Optional.of(user));
        when(twoFactorRepository.findByUserId(7)).thenReturn(Optional.of(twoFactor));
        when(managementService.verifyEnabledCode(twoFactor, "123456")).thenReturn(null);
        when(authService.completeTwoFactorLogin(user, request)).thenReturn(currentUser);
        TwoFactorLoginService service = new TwoFactorLoginService(
                sessionService,
                userRepository,
                twoFactorRepository,
                managementService,
                authService
        );

        var result = service.login("123456", request);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).isSameAs(currentUser);
        assertThat(sessionService.readPendingUserId(request)).isEmpty();
        verify(authService).completeTwoFactorLogin(user, request);
    }
}
