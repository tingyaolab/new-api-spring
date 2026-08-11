package com.tingyao.ai.newapi.bootstrap.init.lifecycle;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.infrastructure.persistence.setup.entity.SetupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.setup.mapper.SetupMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SetupStateServiceTest {

    @Test
    void treatsExistingSetupRecordAsInitializedWithoutRootUser() {
        SetupMapper setupMapper = mock(SetupMapper.class);
        UserMapper userMapper = mock(UserMapper.class);
        when(setupMapper.selectCount(any())).thenReturn(1L);
        when(userMapper.selectCount(any())).thenReturn(0L);

        SetupStateService setupStateService = service(setupMapper, userMapper);

        SetupStateSnapshot snapshot = setupStateService.refreshSnapshot();

        assertThat(snapshot.isSetupRecordExists()).isTrue();
        assertThat(snapshot.isRootUserExists()).isFalse();
        assertThat(snapshot.isInitialized()).isTrue();
    }

    @Test
    void createsSetupRecordWithConfiguredVersion() {
        SetupMapper setupMapper = mock(SetupMapper.class);
        when(setupMapper.insert(any(SetupEntity.class))).thenReturn(1);

        SetupStateService setupStateService = service(setupMapper, mock(UserMapper.class));

        setupStateService.createSetupRecord();

        ArgumentCaptor<SetupEntity> setupCaptor = ArgumentCaptor.forClass(SetupEntity.class);
        verify(setupMapper).insert(setupCaptor.capture());
        assertThat(setupCaptor.getValue().getVersion()).isEqualTo("0.1.0-SNAPSHOT");
        assertThat(setupCaptor.getValue().getInitializedAt()).isPositive();
    }

    @SuppressWarnings("unchecked")
    private SetupStateService service(SetupMapper setupMapper, UserMapper userMapper) {
        ObjectProvider<SetupMapper> setupMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<UserMapper> userMapperProvider = mock(ObjectProvider.class);
        when(setupMapperProvider.getIfAvailable()).thenReturn(setupMapper);
        when(userMapperProvider.getIfAvailable()).thenReturn(userMapper);

        NewApiProperties properties = new NewApiProperties();
        properties.getDatasource().setEnabled(true);
        return new SetupStateService(setupMapperProvider, userMapperProvider, properties);
    }
}
