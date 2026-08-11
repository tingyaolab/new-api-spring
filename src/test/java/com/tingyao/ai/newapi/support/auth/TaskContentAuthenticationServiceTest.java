package com.tingyao.ai.newapi.support.auth;

import com.tingyao.ai.newapi.support.web.ClientIpResolver;

import com.tingyao.ai.newapi.domain.token.auth.TokenAuthService;
import com.tingyao.ai.newapi.domain.token.auth.ValidatedToken;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskContentAuthenticationServiceTest {

    @Test
    void usesEnabledSessionBeforeTokenAuthentication() {
        UserSessionService userSessionService = mock(UserSessionService.class);
        TokenAuthService tokenAuthService = mock(TokenAuthService.class);
        HttpServletRequest request = new MockHttpServletRequest();
        when(userSessionService.readEnabledUserId(request)).thenReturn(Optional.of(7));

        Integer userId = new TaskContentAuthenticationService(
                userSessionService, tokenAuthService, new ClientIpResolver())
                .authenticate(request);

        assertThat(userId).isEqualTo(7);
        verify(tokenAuthService, never()).extractToken(request);
    }

    @Test
    void fallsBackToApiTokenWhenSessionIsUnavailable() {
        UserSessionService userSessionService = mock(UserSessionService.class);
        TokenAuthService tokenAuthService = mock(TokenAuthService.class);
        HttpServletRequest request = new MockHttpServletRequest();
        TokenEntity tokenEntity = new TokenEntity();
        tokenEntity.setUserId(9);
        ValidatedToken validatedToken = mock(ValidatedToken.class);
        when(userSessionService.readEnabledUserId(request)).thenReturn(Optional.empty());
        when(tokenAuthService.extractToken(request)).thenReturn(Optional.of("sk-demo"));
        when(tokenAuthService.validate("sk-demo", false, "127.0.0.1")).thenReturn(validatedToken);
        when(validatedToken.getTokenEntity()).thenReturn(tokenEntity);

        Integer userId = new TaskContentAuthenticationService(
                userSessionService, tokenAuthService, new ClientIpResolver())
                .authenticate(request);

        assertThat(userId).isEqualTo(9);
        verify(tokenAuthService).validate("sk-demo", false, "127.0.0.1");
    }
}
