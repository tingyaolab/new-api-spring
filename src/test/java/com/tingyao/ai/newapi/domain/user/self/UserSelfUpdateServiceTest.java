package com.tingyao.ai.newapi.domain.user.self;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.user.self.model.UserSelfUpdateCommand;
import com.tingyao.ai.newapi.domain.user.self.model.UserSelfUpdateMode;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserSelfUpdateServiceTest {

    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private ObjectMapper objectMapper;
    private UserSelfUpdateService service;
    private UserEntity currentUser;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        objectMapper = new ObjectMapper();
        service = new UserSelfUpdateService(userRepository, passwordEncoder, objectMapper);
        currentUser = new UserEntity();
        currentUser.setId(7);
        currentUser.setUsername("alice");
        currentUser.setDisplayName("Alice");
        currentUser.setPassword("stored-hash");
        currentUser.setSetting("{\"notify_type\":\"email\",\"billing_preference\":\"wallet\",\"language\":\"en\"}");
        when(userRepository.findById(7)).thenReturn(Optional.of(currentUser));
    }

    @Test
    void updatesLanguageWithoutDroppingOtherSettings() throws Exception {
        UserSelfUpdateCommand command = new UserSelfUpdateCommand();
        command.setLanguagePresent(true);
        command.setLanguage("zh-CN");

        UserSelfUpdateMode mode = service.update(7, command);

        ArgumentCaptor<String> settingCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).updateSetting(eq(7), settingCaptor.capture());
        JsonNode setting = objectMapper.readTree(settingCaptor.getValue());
        assertThat(mode).isEqualTo(UserSelfUpdateMode.LANGUAGE);
        assertThat(setting.path("language").asText()).isEqualTo("zh-CN");
        assertThat(setting.path("notify_type").asText()).isEqualTo("email");
        assertThat(setting.path("billing_preference").asText()).isEqualTo("wallet");
        assertThat(setting.path("gotify_priority").asInt()).isZero();
    }

    @Test
    void givesSidebarBranchPriorityOverLanguage() throws Exception {
        UserSelfUpdateCommand command = new UserSelfUpdateCommand();
        command.setSidebarModulesPresent(true);
        command.setSidebarModules("{\"chat\":true}");
        command.setLanguagePresent(true);
        command.setLanguage("zh-CN");

        UserSelfUpdateMode mode = service.update(7, command);

        ArgumentCaptor<String> settingCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).updateSetting(eq(7), settingCaptor.capture());
        JsonNode setting = objectMapper.readTree(settingCaptor.getValue());
        assertThat(mode).isEqualTo(UserSelfUpdateMode.SIDEBAR);
        assertThat(setting.path("sidebar_modules").asText()).isEqualTo("{\"chat\":true}");
        assertThat(setting.path("language").asText()).isEqualTo("en");
    }

    @Test
    void updatesOnlyWhitelistedProfileFieldsAndHashesPassword() {
        UserSelfUpdateCommand command = new UserSelfUpdateCommand();
        command.setUsername("bob");
        command.setDisplayName("Bob");
        command.setPassword("new-pass-123");
        command.setOriginalPassword("old-pass-123");
        when(userRepository.existsByUsername("bob", 7)).thenReturn(false);
        when(passwordEncoder.matches("old-pass-123", "stored-hash")).thenReturn(true);
        when(passwordEncoder.encode("new-pass-123")).thenReturn("new-hash");

        UserSelfUpdateMode mode = service.update(7, command);

        ArgumentCaptor<UserEntity> entityCaptor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepository).update(entityCaptor.capture());
        UserEntity update = entityCaptor.getValue();
        assertThat(mode).isEqualTo(UserSelfUpdateMode.PROFILE);
        assertThat(update.getId()).isEqualTo(7);
        assertThat(update.getUsername()).isEqualTo("bob");
        assertThat(update.getDisplayName()).isEqualTo("Bob");
        assertThat(update.getPassword()).isEqualTo("new-hash");
        assertThat(update.getRole()).isNull();
        assertThat(update.getQuota()).isNull();
        assertThat(update.getUserGroup()).isNull();
        assertThat(update.getEmail()).isNull();
    }

    @Test
    void emptyProfileFieldsKeepExistingValues() {
        UserSelfUpdateCommand command = new UserSelfUpdateCommand();
        command.setUsername("");
        command.setDisplayName("");
        command.setPassword("");

        UserSelfUpdateMode mode = service.update(7, command);

        assertThat(mode).isEqualTo(UserSelfUpdateMode.PROFILE);
        verify(userRepository, never()).update(any(UserEntity.class));
    }

    @Test
    void rejectsPasswordChangeWhenCurrentPasswordIsUnset() {
        currentUser.setPassword("");
        UserSelfUpdateCommand command = passwordCommand();

        assertThatThrownBy(() -> service.update(7, command))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.USER_PASSWORD_UNSET);
        verify(userRepository, never()).update(any(UserEntity.class));
    }

    @Test
    void rejectsPasswordChangeWhenOriginalPasswordDoesNotMatch() {
        UserSelfUpdateCommand command = passwordCommand();
        when(passwordEncoder.matches("old-pass-123", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.update(7, command))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.USER_ORIGINAL_PASSWORD_ERROR);
        verify(userRepository, never()).update(any(UserEntity.class));
    }

    @Test
    void validatesProfileLengthByUnicodeCodePoint() {
        UserSelfUpdateCommand command = new UserSelfUpdateCommand();
        command.setDisplayName("😀".repeat(21));

        assertThatThrownBy(() -> service.update(7, command))
                .isInstanceOf(I18nBusinessException.class)
                .hasMessage(I18nMessageKeys.COMMON_INVALID_INPUT);
        verify(userRepository, never()).update(any(UserEntity.class));
    }

    private UserSelfUpdateCommand passwordCommand() {
        UserSelfUpdateCommand command = new UserSelfUpdateCommand();
        command.setPassword("new-pass-123");
        command.setOriginalPassword("old-pass-123");
        return command;
    }
}
