package com.tingyao.ai.newapi.infrastructure.persistence.user.repository;

import com.tingyao.ai.newapi.infrastructure.persistence.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserRepositoryEmailBindingTest {

    @Test
    void bindsEmailAfterLockAndIncludingDeletedUniquenessCheck() {
        UserMapper userMapper = mock(UserMapper.class);
        ObjectProvider<UserMapper> provider = provider(userMapper);
        when(userMapper.selectIdsByEmailForUpdate("alice@example.com")).thenReturn(List.of());
        when(userMapper.countByNormalizedEmailExcludingUser("alice@example.com", 7)).thenReturn(0L);
        when(userMapper.updateEmail(7, "alice@example.com")).thenReturn(1);

        boolean bound = new UserRepository(provider).bindEmail(7, "alice@example.com");

        assertThat(bound).isTrue();
        verify(userMapper).selectIdsByEmailForUpdate("alice@example.com");
        verify(userMapper).countByNormalizedEmailExcludingUser("alice@example.com", 7);
        verify(userMapper).updateEmail(7, "alice@example.com");
    }

    @Test
    void conflictDoesNotUpdateCurrentUser() {
        UserMapper userMapper = mock(UserMapper.class);
        ObjectProvider<UserMapper> provider = provider(userMapper);
        when(userMapper.countByNormalizedEmailExcludingUser("alice@example.com", 7)).thenReturn(1L);

        boolean bound = new UserRepository(provider).bindEmail(7, "alice@example.com");

        assertThat(bound).isFalse();
        verify(userMapper, never()).updateEmail(7, "alice@example.com");
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<UserMapper> provider(UserMapper userMapper) {
        ObjectProvider<UserMapper> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(userMapper);
        return provider;
    }
}
