package com.tingyao.ai.newapi.domain.notification.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.tingyao.ai.newapi.domain.notification.delivery.NotificationContentRenderer;
import com.tingyao.ai.newapi.domain.notification.enums.NotificationMethod;
import com.tingyao.ai.newapi.domain.notification.model.SmtpSettings;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettings;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SmtpNotificationEmailServiceTest {

    private final SmtpSettingsResolver smtpSettingsResolver = mock(SmtpSettingsResolver.class);
    private final SmtpMailGateway smtpMailGateway = mock(SmtpMailGateway.class);
    private final SmtpNotificationEmailService service = new SmtpNotificationEmailService(
            smtpSettingsResolver, smtpMailGateway, new NotificationContentRenderer());

    @Test
    void prefersNotificationEmailAndRendersTemplateValues() {
        SmtpSettings smtpSettings = smtpSettings();
        when(smtpSettingsResolver.resolve()).thenReturn(smtpSettings);
        UserEntity userEntity = user("account@example.com");
        UserNotificationSettings settings = notificationSettings("notice@example.com; copy@example.com");
        UserNotificationMessage message = new UserNotificationMessage(
                1, "quota_exceed", "Quota", "Remaining {{value}}", List.of(8));

        service.send(userEntity, settings, message);

        ArgumentCaptor<List<String>> recipientsCaptor = listCaptor();
        verify(smtpMailGateway).send(eq(smtpSettings), eq("Quota"), recipientsCaptor.capture(),
                eq("Remaining 8"));
        assertThat(recipientsCaptor.getValue()).containsExactly("notice@example.com", "copy@example.com");
    }

    @Test
    void fallsBackToAccountEmailWhenNotificationEmailIsBlank() {
        SmtpSettings smtpSettings = smtpSettings();
        when(smtpSettingsResolver.resolve()).thenReturn(smtpSettings);

        service.send(user("account@example.com"), notificationSettings(""),
                new UserNotificationMessage(1, "quota_exceed", "Quota", "Remaining"));

        verify(smtpMailGateway).send(eq(smtpSettings), eq("Quota"), eq(List.of("account@example.com")),
                eq("Remaining"));
    }

    @Test
    void skipsEmailWhenNeitherConfiguredNorAccountEmailExists() {
        service.send(user(""), notificationSettings(""),
                new UserNotificationMessage(1, "quota_exceed", "Quota", "Remaining"));

        verifyNoInteractions(smtpSettingsResolver, smtpMailGateway);
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<List<String>> listCaptor() {
        return (ArgumentCaptor<List<String>>) (ArgumentCaptor<?>) ArgumentCaptor.forClass(List.class);
    }

    private UserEntity user(String email) {
        UserEntity userEntity = new UserEntity();
        userEntity.setEmail(email);
        return userEntity;
    }

    private UserNotificationSettings notificationSettings(String notificationEmail) {
        return new UserNotificationSettings(NotificationMethod.EMAIL, 100, notificationEmail,
                "", "", "", "", "", 0, false);
    }

    private SmtpSettings smtpSettings() {
        return new SmtpSettings("smtp.example.com", 587, "sender@example.com", "sender@example.com", "secret",
                false, true, false, false, "New API");
    }
}
