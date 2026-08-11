package com.tingyao.ai.newapi.domain.auth.passwordreset;

import com.tingyao.ai.newapi.domain.notification.mail.SmtpMailGateway;
import com.tingyao.ai.newapi.domain.notification.mail.SmtpSettingsResolver;
import com.tingyao.ai.newapi.domain.notification.model.SmtpSettings;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordResetMailServiceTest {

    @Test
    void buildsGoCompatibleResetLinkAndMailContent() {
        SmtpSettingsResolver settingsResolver = mock(SmtpSettingsResolver.class);
        SmtpMailGateway mailGateway = mock(SmtpMailGateway.class);
        OptionService optionService = mock(OptionService.class);
        SmtpSettings settings = new SmtpSettings(
                "smtp.example.com", 587, "sender@example.com", "sender@example.com", "secret",
                false, true, false, false, "New API"
        );
        when(settingsResolver.resolve()).thenReturn(settings);
        when(optionService.getValue("ServerAddress")).thenReturn(Optional.of("https://new-api.example.com"));
        PasswordResetMailService service = new PasswordResetMailService(
                settingsResolver,
                mailGateway,
                optionService
        );

        service.send("alice@example.com", "reset-token");

        ArgumentCaptor<String> contentCaptor = ArgumentCaptor.forClass(String.class);
        verify(mailGateway).send(
                org.mockito.ArgumentMatchers.eq(settings),
                org.mockito.ArgumentMatchers.eq("New API密码重置"),
                org.mockito.ArgumentMatchers.eq(List.of("alice@example.com")),
                contentCaptor.capture()
        );
        String expectedLink = "https://new-api.example.com/user/reset?email=alice@example.com&token=reset-token";
        assertThat(contentCaptor.getValue()).contains("<a href='" + expectedLink + "'>此处</a>");
        assertThat(contentCaptor.getValue()).contains("重置链接 10 分钟内有效");
    }
}
