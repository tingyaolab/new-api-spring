package com.tingyao.ai.newapi.domain.security.twofactor;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.infrastructure.persistence.security.entity.TwoFactorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.security.repository.TwoFactorRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminTwoFactorServiceTest {

    private final TwoFactorRepository twoFactorRepository = mock(TwoFactorRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private AdminTwoFactorService service;

    @BeforeEach
    void setUp() {
        service = new AdminTwoFactorService(twoFactorRepository, userRepository);
    }

    @Test
    void statsUseGoOneDecimalPercentageFormat() {
        when(userRepository.countActiveUsers()).thenReturn(8L);
        when(twoFactorRepository.countEnabledConfigurations()).thenReturn(3L);

        var result = service.getStats();

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData().totalUsers()).isEqualTo(8L);
        assertThat(result.getData().enabledUsers()).isEqualTo(3L);
        assertThat(result.getData().enabledRate()).isEqualTo("37.5%");
    }

    @Test
    void zeroUsersProduceZeroRate() {
        when(userRepository.countActiveUsers()).thenReturn(0L);
        when(twoFactorRepository.countEnabledConfigurations()).thenReturn(0L);

        assertThat(service.getStats().getData().enabledRate()).isEqualTo("0.0%");
    }

    @Test
    void administratorCanDisableCommonUserConfiguration() {
        when(userRepository.findById(7)).thenReturn(Optional.of(user(7, AuthConstants.ROLE_COMMON_USER)));
        when(twoFactorRepository.findByUserId(7)).thenReturn(Optional.of(new TwoFactorEntity()));

        var result = service.forceDisable(7, actor(AuthConstants.ROLE_ADMIN_USER));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.TWOFA_ADMIN_DISABLE_SUCCESS);
        verify(twoFactorRepository).hardDeleteConfiguration(7);
    }

    @Test
    void administratorCannotDisablePeerAdministrator() {
        when(userRepository.findById(7)).thenReturn(Optional.of(user(7, AuthConstants.ROLE_ADMIN_USER)));

        var result = service.forceDisable(7, actor(AuthConstants.ROLE_ADMIN_USER));

        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.TWOFA_ADMIN_ROLE_FORBIDDEN);
        verify(twoFactorRepository, never()).hardDeleteConfiguration(7);
    }

    @Test
    void rootCanDisableRootConfigurationLikeGo() {
        when(userRepository.findById(7)).thenReturn(Optional.of(user(7, AuthConstants.ROLE_ROOT_USER)));
        when(twoFactorRepository.findByUserId(7)).thenReturn(Optional.of(new TwoFactorEntity()));

        var result = service.forceDisable(7, actor(AuthConstants.ROLE_ROOT_USER));

        assertThat(result.isSuccess()).isTrue();
        verify(twoFactorRepository).hardDeleteConfiguration(7);
    }

    @Test
    void missingConfigurationReturnsExistingTwoFactorMessage() {
        when(userRepository.findById(7)).thenReturn(Optional.of(user(7, AuthConstants.ROLE_COMMON_USER)));
        when(twoFactorRepository.findByUserId(7)).thenReturn(Optional.empty());

        var result = service.forceDisable(7, actor(AuthConstants.ROLE_ADMIN_USER));

        assertThat(result.getMessageKey()).isEqualTo(I18nMessageKeys.TWOFA_NOT_ENABLED);
        verify(twoFactorRepository, never()).hardDeleteConfiguration(7);
    }

    private UserEntity user(int id, int role) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setRole(role);
        return user;
    }

    private AuthContext actor(int role) {
        return new AuthContext(1, "admin", "Admin", role,
                AuthConstants.USER_STATUS_ENABLED, "default", false);
    }
}
