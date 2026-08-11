package com.tingyao.ai.newapi.domain.notification.mail;

import static org.assertj.core.api.Assertions.assertThat;

import com.tingyao.ai.newapi.domain.notification.model.SmtpSettings;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

class JavaMailSmtpGatewayTest {

    private final JavaMailSmtpGateway gateway = new JavaMailSmtpGateway();

    @Test
    void configuresImplicitTlsAndForcedLogin() {
        JavaMailSenderImpl sender = gateway.createMailSender(settings(465, false, false, true, true));

        assertThat(sender.getJavaMailProperties()).containsEntry("mail.smtp.ssl.enable", "true");
        assertThat(sender.getJavaMailProperties()).containsEntry("mail.smtp.starttls.enable", "false");
        assertThat(sender.getJavaMailProperties()).containsEntry("mail.smtp.ssl.trust", "*");
        assertThat(sender.getJavaMailProperties()).containsEntry("mail.smtp.auth.mechanisms", "LOGIN");
    }

    @Test
    void configuresRequiredStartTlsWhenEnabled() {
        JavaMailSenderImpl sender = gateway.createMailSender(settings(587, false, true, false, false));

        assertThat(sender.getJavaMailProperties()).containsEntry("mail.smtp.ssl.enable", "false");
        assertThat(sender.getJavaMailProperties()).containsEntry("mail.smtp.starttls.enable", "true");
        assertThat(sender.getJavaMailProperties()).containsEntry("mail.smtp.starttls.required", "true");
    }

    private SmtpSettings settings(int port,
                                  boolean sslEnabled,
                                  boolean startTlsEnabled,
                                  boolean insecureSkipVerify,
                                  boolean forceAuthLogin) {
        return new SmtpSettings("smtp.example.com", port, "sender@example.com", "sender@example.com", "secret",
                sslEnabled, startTlsEnabled, insecureSkipVerify, forceAuthLogin, "New API");
    }
}
