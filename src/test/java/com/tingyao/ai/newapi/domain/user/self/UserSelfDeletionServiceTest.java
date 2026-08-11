package com.tingyao.ai.newapi.domain.user.self;

import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserSelfDeletionServiceTest {

    private static final Instant DELETE_TIME = Instant.parse("2026-07-31T01:02:03Z");

    private UserRepository userRepository;
    private UserSelfDeletionService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        Clock clock = Clock.fixed(DELETE_TIME, ZoneOffset.UTC);
        service = new UserSelfDeletionService(userRepository, clock);
    }

    @Test
    void softDeletesCurrentCommonUserOnly() {
        when(userRepository.findById(7)).thenReturn(Optional.of(user(7, AuthConstants.ROLE_COMMON_USER)));

        service.delete(7);

        verify(userRepository).softDelete(7, LocalDateTime.ofInstant(DELETE_TIME, ZoneOffset.UTC));
        verify(userRepository, never()).update(org.mockito.ArgumentMatchers.any(UserEntity.class));
    }

    @Test
    void rejectsRootSelfDeletionWithExistingI18nKey() {
        when(userRepository.findById(7)).thenReturn(Optional.of(user(7, AuthConstants.ROLE_ROOT_USER)));

        assertThatThrownBy(() -> service.delete(7))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.USER_CANNOT_DELETE_ROOT_USER);
        verify(userRepository, never()).softDelete(
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class));
    }

    @Test
    void followsGoEqualityCheckForUnknownHigherRole() {
        when(userRepository.findById(7)).thenReturn(Optional.of(user(7, 101)));

        service.delete(7);

        verify(userRepository).softDelete(7, LocalDateTime.ofInstant(DELETE_TIME, ZoneOffset.UTC));
    }

    @Test
    void rejectsMissingCurrentUser() {
        when(userRepository.findById(7)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(7))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.USER_NOT_EXISTS);
        verify(userRepository, never()).softDelete(
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(LocalDateTime.class));
    }

    private UserEntity user(int id, int role) {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(id);
        userEntity.setRole(role);
        userEntity.setStatus(AuthConstants.USER_STATUS_ENABLED);
        return userEntity;
    }
}
