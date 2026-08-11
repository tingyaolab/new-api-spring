package com.tingyao.ai.newapi.domain.auth.oauth;

import com.tingyao.ai.newapi.domain.auth.oauth.provider.OAuthProvider;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.OAuthProviderRegistry;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthIdentityType;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthUserInfo;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationRewardService;
import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationSidebarService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.auth.UserSessionService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.Map;
import java.net.URI;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

class OAuthCallbackServiceTest {

    private final OAuthProviderRegistry registry = mock(OAuthProviderRegistry.class);
    private final UserSessionService sessionService = mock(UserSessionService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final OAuthUserPersistenceService persistenceService = mock(OAuthUserPersistenceService.class);
    private final UserRegistrationSidebarService sidebarService = mock(UserRegistrationSidebarService.class);
    private final UserRegistrationRewardService rewardService = mock(UserRegistrationRewardService.class);
    private final OptionService optionService = mock(OptionService.class);
    private final AuthService authService = mock(AuthService.class);
    private final HttpServletRequest request = mock(HttpServletRequest.class);
    private final OAuthProvider provider = mock(OAuthProvider.class);

    private OAuthCallbackService service;

    @BeforeEach
    void setUp() {
        service = new OAuthCallbackService(registry, sessionService, userRepository, persistenceService,
                sidebarService, rewardService, optionService, authService);
        when(provider.slug()).thenReturn("github");
        when(provider.displayName()).thenReturn("GitHub");
        when(provider.identityType()).thenReturn(OAuthIdentityType.GITHUB);
        when(registry.find("github")).thenReturn(Optional.of(provider));
    }

    @Test
    void unknownProviderIsRejectedBeforeStateValidation() {
        when(registry.find("missing")).thenReturn(Optional.empty());

        var result = service.handle("missing", "code", "state", null, null, request);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OAUTH_UNKNOWN_PROVIDER);
        assertThat(result.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(sessionService, never()).readOAuthState(request);
    }

    @Test
    void mismatchedStateReturnsForbidden() {
        when(sessionService.readOAuthState(request)).thenReturn(Optional.of("expected"));

        var result = service.handle("github", "code", "wrong", null, null, request);

        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OAUTH_STATE_INVALID);
        assertThat(result.getHttpStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(provider, never()).authorize(org.mockito.ArgumentMatchers.eq("code"), any(URI.class));
    }

    @Test
    void disabledProviderIsCheckedBeforeProviderError() {
        validState();
        when(provider.isEnabled()).thenReturn(false);

        var result = service.handle("github", null, "state", "access_denied", "Denied", request);

        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OAUTH_NOT_ENABLED);
        assertThat(result.getParameters()).containsEntry("Provider", "GitHub");
    }

    @Test
    void providerDenialDescriptionIsReturnedOnlyInLoginMode() {
        validState();
        when(provider.isEnabled()).thenReturn(true);
        when(sessionService.readUsername(request)).thenReturn(Optional.empty());

        var result = service.handle("github", null, "state", "access_denied", "User denied access", request);

        assertThat(result.getDirectMessage()).isEqualTo("User denied access");
        verify(provider, never()).authorize(org.mockito.ArgumentMatchers.isNull(), any(URI.class));
    }

    @Test
    void existingNumericIdLogsInWithoutRegistration() {
        validState();
        OAuthUserInfo oauthUser = githubUser("42", "octocat");
        UserEntity user = enabledUser(7, "octocat", "42");
        CurrentUserView view = mock(CurrentUserView.class);
        when(provider.isEnabled()).thenReturn(true);
        when(provider.authorize(org.mockito.ArgumentMatchers.eq("code"), any(URI.class))).thenReturn(oauthUser);
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.GITHUB, "42"))
                .thenReturn(Optional.of(user));
        when(authService.loginByOAuth(user, request, "github")).thenReturn(view);

        var result = service.handle("github", "code", "state", null, null, request);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).isSameAs(view);
        verify(persistenceService, never()).createOAuthUser(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), any(OAuthIdentityType.class),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void legacyGithubLoginIsMigratedToNumericId() {
        validState();
        OAuthUserInfo oauthUser = githubUser("42", "octocat");
        UserEntity user = enabledUser(7, "octocat", "octocat");
        when(provider.isEnabled()).thenReturn(true);
        when(provider.authorize(org.mockito.ArgumentMatchers.eq("code"), any(URI.class))).thenReturn(oauthUser);
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.GITHUB, "42"))
                .thenReturn(Optional.empty());
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.GITHUB, "octocat"))
                .thenReturn(Optional.of(user));

        var result = service.handle("github", "code", "state", null, null, request);

        assertThat(result.isSuccess()).isTrue();
        verify(userRepository).updateOAuthIdentity(7, OAuthIdentityType.GITHUB, "42");
        verify(authService).loginByOAuth(user, request, "github");
    }

    @Test
    void bindingChecksLegacyIdAndDoesNotOverwriteUser() {
        validState();
        OAuthUserInfo oauthUser = githubUser("42", "octocat");
        when(provider.isEnabled()).thenReturn(true);
        when(provider.authorize(org.mockito.ArgumentMatchers.eq("code"), any(URI.class))).thenReturn(oauthUser);
        when(sessionService.readUsername(request)).thenReturn(Optional.of("alice"));
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.GITHUB, "42"))
                .thenReturn(Optional.empty());
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.GITHUB, "octocat"))
                .thenReturn(Optional.of(enabledUser(9, "other", "octocat")));

        var result = service.handle("github", "code", "state", null, null, request);

        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OAUTH_ALREADY_BOUND);
        verify(sessionService, never()).readUserId(request);
    }

    private void validState() {
        when(sessionService.readOAuthState(request)).thenReturn(Optional.of("state"));
        when(sessionService.readUsername(request)).thenReturn(Optional.empty());
    }

    private OAuthUserInfo githubUser(String id, String login) {
        return new OAuthUserInfo(id, login, "The Octocat", "octocat@example.com",
                Map.of("legacy_id", login));
    }

    private UserEntity enabledUser(int id, String username, String githubId) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setUsername(username);
        user.setGithubId(githubId);
        user.setStatus(1);
        return user;
    }
}
