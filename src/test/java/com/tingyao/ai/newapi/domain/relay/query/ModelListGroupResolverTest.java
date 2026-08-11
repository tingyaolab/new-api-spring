package com.tingyao.ai.newapi.domain.relay.query;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupResolver;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ModelListGroupResolverTest {

    private final AutoGroupResolver autoGroupResolver = mock(AutoGroupResolver.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ModelListGroupResolver groupResolver = new ModelListGroupResolver(autoGroupResolver, userRepository);

    @Test
    void resolvesAutoGroupsFromTokenContextUserGroup() {
        TokenContext tokenContext = tokenContext("vip", "auto");
        when(autoGroupResolver.resolveForUser("vip")).thenReturn(List.of("vip", "default"));

        assertThat(groupResolver.resolveOwnerGroups(tokenContext)).containsExactly("vip", "default");

        verifyNoInteractions(userRepository);
    }

    @Test
    void resolvesBlankTokenGroupFromPersistedUserGroup() {
        TokenContext tokenContext = tokenContext("", "");
        UserEntity userEntity = new UserEntity();
        userEntity.setUserGroup("default");
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.findById(10)).thenReturn(Optional.of(userEntity));

        assertThat(groupResolver.resolveOwnerGroups(tokenContext)).containsExactly("default");

        verify(userRepository).findById(10);
    }

    @Test
    void keepsExplicitTokenGroupWithoutLoadingUserGroup() {
        assertThat(groupResolver.resolveOwnerGroups(tokenContext("", "vip"))).containsExactly("vip");

        verifyNoInteractions(autoGroupResolver, userRepository);
    }

    private TokenContext tokenContext(String userGroup, String tokenGroup) {
        return new TokenContext(1, 10, "test-token", 100, 0, false,
                false, "", userGroup, tokenGroup, false, null, -1L, false);
    }
}
