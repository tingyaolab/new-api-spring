package com.tingyao.ai.newapi.domain.auth.wechat;

import com.tingyao.ai.newapi.domain.auth.oauth.OAuthUserPersistenceService;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthIdentityType;
import com.tingyao.ai.newapi.domain.auth.wechat.transport.WeChatIdentityClient;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationRewardService;
import com.tingyao.ai.newapi.domain.user.registration.UserRegistrationSidebarService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.auth.CurrentUserView;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WeChatAuthenticationServiceTest {

    private final WeChatIdentityClient identityClient = mock(WeChatIdentityClient.class);
    private final OptionService optionService = mock(OptionService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final OAuthUserPersistenceService persistenceService = mock(OAuthUserPersistenceService.class);
    private final UserRegistrationSidebarService sidebarService = mock(UserRegistrationSidebarService.class);
    private final UserRegistrationRewardService rewardService = mock(UserRegistrationRewardService.class);
    private final AuthService authService = mock(AuthService.class);
    private final HttpServletRequest request = mock(HttpServletRequest.class);

    private WeChatAuthenticationService service;

    @BeforeEach
    void setUp() {
        service = new WeChatAuthenticationService(identityClient, optionService, userRepository,
                persistenceService, sidebarService, rewardService, authService);
        when(optionService.getValue("WeChatAuthEnabled")).thenReturn(Optional.of("true"));
        when(optionService.getValue("RegisterEnabled")).thenReturn(Optional.of("true"));
        when(identityClient.exchangeCode("code")).thenReturn("wx-100");
    }

    @Test
    void existingActiveIdentityLogsIn() {
        UserEntity user = user(7, 1);
        CurrentUserView view = mock(CurrentUserView.class);
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.WECHAT, "wx-100"))
                .thenReturn(Optional.of(user));
        when(authService.loginByOAuth(user, request, "wechat")).thenReturn(view);

        var result = service.login("code", request);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).isSameAs(view);
        verify(persistenceService, never()).createOAuthUser(
                any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void softDeletedIdentityCannotRegisterAgain() {
        UserEntity user = user(7, 1);
        user.setDeletedAt(LocalDateTime.now());
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.WECHAT, "wx-100"))
                .thenReturn(Optional.of(user));

        var result = service.login("code", request);

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OAUTH_USER_DELETED);
        verify(persistenceService, never()).createOAuthUser(
                any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void createsGoCompatibleUsernameWhenRegistrationIsOpen() {
        UserEntity created = user(11, 1);
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.WECHAT, "wx-100"))
                .thenReturn(Optional.empty());
        when(userRepository.maxUserIdIncludingDeleted()).thenReturn(10);
        when(optionService.getValue("QuotaForNewUser")).thenReturn(Optional.of("500"));
        when(persistenceService.createOAuthUser(
                "wechat_11", "WeChat User", "", OAuthIdentityType.WECHAT, "wx-100", 0, 500))
                .thenReturn(created);

        var result = service.login("code", request);

        assertThat(result.isSuccess()).isTrue();
        verify(sidebarService).initializeDefaultSidebar(created);
        verify(rewardService).applyRewards(org.mockito.ArgumentMatchers.eq(created),
                org.mockito.ArgumentMatchers.eq(0), any());
    }

    @Test
    void registrationSwitchBlocksUnknownIdentity() {
        when(optionService.getValue("RegisterEnabled")).thenReturn(Optional.of("false"));
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.WECHAT, "wx-100"))
                .thenReturn(Optional.empty());

        var result = service.login("code", request);

        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.USER_REGISTER_DISABLED);
    }

    @Test
    void bindingChecksSoftDeletedRowsAndDoesNotOverwrite() {
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.WECHAT, "wx-100"))
                .thenReturn(Optional.of(user(9, 1)));

        var result = service.bind(7, "code");

        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.OAUTH_ALREADY_BOUND);
        verify(userRepository, never()).updateOAuthIdentity(any(), any(), any());
    }

    @Test
    void bindingUpdatesOnlyWechatIdentityColumn() {
        when(userRepository.findByOAuthIdentityIncludingDeleted(OAuthIdentityType.WECHAT, "wx-100"))
                .thenReturn(Optional.empty());
        when(userRepository.findById(7)).thenReturn(Optional.of(user(7, 1)));
        when(userRepository.updateOAuthIdentity(7, OAuthIdentityType.WECHAT, "wx-100")).thenReturn(true);

        var result = service.bind(7, "code");

        assertThat(result.isBind()).isTrue();
        verify(userRepository).updateOAuthIdentity(7, OAuthIdentityType.WECHAT, "wx-100");
    }

    private UserEntity user(int id, int status) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setUsername("user-" + id);
        user.setStatus(status);
        return user;
    }
}
