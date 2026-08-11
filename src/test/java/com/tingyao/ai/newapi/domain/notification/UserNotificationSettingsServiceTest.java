package com.tingyao.ai.newapi.domain.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettingsUpdateCommand;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserNotificationSettingsServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserNotificationSettingsService service = new UserNotificationSettingsService(
            userRepository, new NotificationSettingsParser(objectMapper), objectMapper);

    @Test
    void updateRebuildsSettingsAndKeepsAdminModelUpdatePreference() throws Exception {
        UserEntity userEntity = user(10,
                "{\"language\":\"zh\",\"billing_preference\":\"wallet_only\","
                        + "\"upstream_model_update_notify_enabled\":true}");
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));

        service.update(1, emailCommand());

        ArgumentCaptor<String> settingCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).updateSetting(org.mockito.ArgumentMatchers.eq(1), settingCaptor.capture());
        JsonNode setting = objectMapper.readTree(settingCaptor.getValue());
        assertThat(setting.get("notify_type").asText()).isEqualTo("email");
        assertThat(setting.get("notification_email").asText()).isEqualTo("notify@example.com");
        assertThat(setting.get("upstream_model_update_notify_enabled").asBoolean()).isTrue();
        assertThat(setting.has("language")).isFalse();
        assertThat(setting.has("billing_preference")).isFalse();
    }

    @Test
    void updateIgnoresNonAdminModelUpdateToggleAndNormalizesGotifyPriority() throws Exception {
        UserEntity userEntity = user(1, "{\"upstream_model_update_notify_enabled\":true}");
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));
        UserNotificationSettingsUpdateCommand command = new UserNotificationSettingsUpdateCommand();
        command.setNotifyType("gotify");
        command.setQuotaWarningThreshold(BigDecimal.valueOf(100));
        command.setGotifyUrl("https://gotify.example.com");
        command.setGotifyToken("token");
        command.setGotifyPriority(11);
        command.setUpstreamModelUpdateNotifyEnabled(false);

        service.update(1, command);

        ArgumentCaptor<String> settingCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).updateSetting(org.mockito.ArgumentMatchers.eq(1), settingCaptor.capture());
        JsonNode setting = objectMapper.readTree(settingCaptor.getValue());
        assertThat(setting.get("gotify_priority").asInt()).isEqualTo(5);
        assertThat(setting.get("upstream_model_update_notify_enabled").asBoolean()).isTrue();
    }

    @Test
    void updateRejectsWebhookWithoutUrl() {
        UserNotificationSettingsUpdateCommand command = new UserNotificationSettingsUpdateCommand();
        command.setNotifyType("webhook");
        command.setQuotaWarningThreshold(BigDecimal.ONE);

        assertThatThrownBy(() -> service.update(1, command))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Webhook URL is invalid");
    }

    private UserNotificationSettingsUpdateCommand emailCommand() {
        UserNotificationSettingsUpdateCommand command = new UserNotificationSettingsUpdateCommand();
        command.setNotifyType("email");
        command.setQuotaWarningThreshold(BigDecimal.valueOf(100));
        command.setNotificationEmail("notify@example.com");
        command.setGotifyPriority(0);
        return command;
    }

    private UserEntity user(int role, String setting) {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(1);
        userEntity.setRole(role);
        userEntity.setSetting(setting);
        return userEntity;
    }
}
