package com.tingyao.ai.newapi.domain.setup;

import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateService;
import com.tingyao.ai.newapi.bootstrap.init.lifecycle.SetupStateSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.setup.model.SetupInitializationCommand;
import com.tingyao.ai.newapi.domain.setup.model.SetupInitializationResult;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SetupInitializationServiceTest {

    private SetupStateService setupStateService;
    private UserRepository userRepository;
    private OptionService optionService;
    private PasswordEncoder passwordEncoder;
    private SetupInitializationService setupInitializationService;

    @BeforeEach
    void setUp() {
        setupStateService = mock(SetupStateService.class);
        userRepository = mock(UserRepository.class);
        optionService = mock(OptionService.class);
        passwordEncoder = mock(PasswordEncoder.class);
        setupInitializationService = new SetupInitializationService(
                setupStateService, userRepository, optionService, passwordEncoder);
    }

    @Test
    void initializesRootUserModesAndSetupRecord() {
        when(setupStateService.refreshSnapshot()).thenReturn(
                new SetupStateSnapshot(false, false),
                new SetupStateSnapshot(true, true));
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(passwordEncoder.encode("password1")).thenReturn("encoded-password");

        SetupInitializationResult result = setupInitializationService.initialize(command());

        assertThat(result.isSuccessful()).isTrue();
        ArgumentCaptor<UserEntity> userCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).insert(userCaptor.capture());
        UserEntity rootUser = userCaptor.getValue();
        assertThat(rootUser.getUsername()).isEqualTo("root");
        assertThat(rootUser.getPassword()).isEqualTo("encoded-password");
        assertThat(rootUser.getRole()).isEqualTo(AuthConstants.ROLE_ROOT_USER);
        assertThat(rootUser.getQuota()).isEqualTo(100000000);
        assertThat(rootUser.getUserGroup()).isEqualTo("default");
        verify(optionService).updateValue("SelfUseModeEnabled", "true");
        verify(optionService).updateValue("DemoSiteEnabled", "false");
        verify(setupStateService).createSetupRecord();
    }

    @Test
    void skipsRootCreationWhenRootAlreadyExists() {
        when(setupStateService.refreshSnapshot()).thenReturn(
                new SetupStateSnapshot(false, true),
                new SetupStateSnapshot(true, true));

        SetupInitializationResult result = setupInitializationService.initialize(command());

        assertThat(result.isSuccessful()).isTrue();
        verify(userRepository, never()).insert(any());
        verify(setupStateService).createSetupRecord();
    }

    @Test
    void rejectsUsernameLongerThanGoUtf8Limit() {
        when(setupStateService.refreshSnapshot()).thenReturn(new SetupStateSnapshot(false, false));
        SetupInitializationCommand command = command();
        command.setUsername("中文用户名一");

        SetupInitializationResult result = setupInitializationService.initialize(command);

        assertThat(result.isSuccessful()).isFalse();
        assertThat(result.getMessage()).isEqualTo("用户名长度不能超过12个字符");
        verify(userRepository, never()).insert(any());
    }

    private SetupInitializationCommand command() {
        SetupInitializationCommand command = new SetupInitializationCommand();
        command.setUsername("root");
        command.setPassword("password1");
        command.setConfirmPassword("password1");
        command.setSelfUseModeEnabled(true);
        command.setDemoSiteEnabled(false);
        return command;
    }
}
