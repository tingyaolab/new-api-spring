package com.tingyao.ai.newapi.domain.user.registration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class UserRegistrationSidebarServiceTest {

    @Test
    void initializeDefaultSidebarWritesCommonUserModulesIntoUserSetting() throws Exception {
        UserRepository userRepository = mock(UserRepository.class);
        ObjectMapper objectMapper = new ObjectMapper();
        UserRegistrationSidebarService service = new UserRegistrationSidebarService(userRepository, objectMapper);
        UserEntity userEntity = new UserEntity();
        userEntity.setId(7);
        userEntity.setRole(1);

        service.initializeDefaultSidebar(userEntity);

        ArgumentCaptor<String> settingCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).updateSetting(org.mockito.ArgumentMatchers.eq(7), settingCaptor.capture());
        JsonNode setting = objectMapper.readTree(settingCaptor.getValue());
        JsonNode modules = objectMapper.readTree(setting.get("sidebar_modules").asText());
        assertThat(setting.get("gotify_priority").asInt()).isZero();
        assertThat(modules.get("chat").get("playground").asBoolean()).isTrue();
        assertThat(modules.get("console").get("token").asBoolean()).isTrue();
        assertThat(modules.get("personal").get("topup").asBoolean()).isTrue();
        assertThat(modules.has("admin")).isFalse();
    }
}
