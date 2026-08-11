package com.tingyao.ai.newapi.domain.user.admin;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.user.UserStatusPolicy;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.PasskeyCredentialRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminUserDeletionServiceTest {

    private UserRepository userRepository;
    private TokenRepository tokenRepository;
    private TwoFactorRepository twoFactorRepository;
    private PasskeyCredentialRepository passkeyCredentialRepository;
    private AuthzService authzService;
    private AdminUserDeletionService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        tokenRepository = mock(TokenRepository.class);
        twoFactorRepository = mock(TwoFactorRepository.class);
        passkeyCredentialRepository = mock(PasskeyCredentialRepository.class);
        authzService = mock(AuthzService.class);
        service = new AdminUserDeletionService(
                userRepository,
                tokenRepository,
                twoFactorRepository,
                passkeyCredentialRepository,
                new UserStatusPolicy(),
                authzService
        );
    }

    @Test
    void hardDeletesAuthenticationDataBeforeUser() {
        UserEntity targetUser = user(8, AuthConstants.ROLE_COMMON_USER);
        when(userRepository.findById(8)).thenReturn(Optional.of(targetUser));

        service.delete(8, actor(AuthConstants.ROLE_ADMIN_USER));

        InOrder deletionOrder = inOrder(
                twoFactorRepository, passkeyCredentialRepository, tokenRepository, userRepository);
        deletionOrder.verify(twoFactorRepository).hardDeleteConfiguration(8);
        deletionOrder.verify(passkeyCredentialRepository).deleteByUserId(8);
        deletionOrder.verify(tokenRepository).hardDeleteByUserId(8);
        deletionOrder.verify(userRepository).hardDelete(8);
        verify(authzService).clearUserAuthorization(8);
    }

    @Test
    void rejectsTargetWithSameOrHigherRole() {
        when(userRepository.findById(8)).thenReturn(Optional.of(user(8, AuthConstants.ROLE_ADMIN_USER)));

        assertThatThrownBy(() -> service.delete(8, actor(AuthConstants.ROLE_ADMIN_USER)))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.USER_NO_PERMISSION_HIGHER_LEVEL);
        verify(userRepository, never()).hardDelete(8);
    }

    @Test
    void rejectsMissingTargetUser() {
        when(userRepository.findById(8)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(8, actor(AuthConstants.ROLE_ROOT_USER)))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.USER_NOT_EXISTS);
        verify(userRepository, never()).hardDelete(8);
    }

    private AuthContext actor(int role) {
        return new AuthContext(7, "admin", "Admin", role, 1, "default", false);
    }

    private UserEntity user(int id, int role) {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(id);
        userEntity.setUsername("target");
        userEntity.setRole(role);
        return userEntity;
    }
}
