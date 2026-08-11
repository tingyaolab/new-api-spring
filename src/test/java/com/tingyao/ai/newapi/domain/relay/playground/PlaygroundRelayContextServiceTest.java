package com.tingyao.ai.newapi.domain.relay.playground;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.model.UserModelQueryService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlaygroundRelayContextServiceTest {

    @Test
    void createsTransientTokenContextForSelectedGroup() {
        UserRepository userRepository = mock(UserRepository.class);
        UserModelQueryService userModelQueryService = mock(UserModelQueryService.class);
        PlaygroundRelayContextService service = new PlaygroundRelayContextService(userRepository, userModelQueryService);
        UserEntity userEntity = new UserEntity();
        userEntity.setId(7);
        userEntity.setUserGroup("default");
        userEntity.setQuota(9000);
        userEntity.setUsedQuota(120);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.findById(7)).thenReturn(Optional.of(userEntity));
        when(userModelQueryService.resolvePlaygroundGroup("default", "vip")).thenReturn("vip");

        TokenContext tokenContext = service.create(authContext(), "vip");

        assertThat(tokenContext.getTokenId()).isNull();
        assertThat(tokenContext.getUserId()).isEqualTo(7);
        assertThat(tokenContext.getTokenName()).isEqualTo("playground-vip");
        assertThat(tokenContext.getTokenGroup()).isEqualTo("vip");
        assertThat(tokenContext.getUserGroup()).isEqualTo("default");
        assertThat(tokenContext.isModelLimitsEnabled()).isFalse();
        verify(userModelQueryService).resolvePlaygroundGroup(eq("default"), eq("vip"));
    }

    private AuthContext authContext() {
        return new AuthContext(7, "playground-user", "Playground User", 1, 1, "default", false);
    }
}
