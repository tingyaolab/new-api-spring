package com.tingyao.ai.newapi.domain.notification.mail;

import com.tingyao.ai.newapi.domain.notification.model.SmtpSettings;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** 使用 Spring JavaMail 发送与 Go SendEmail 等价的 HTML 邮件。 */
@Component
public class JavaMailSmtpGateway implements SmtpMailGateway {

    @Override
    public void send(SmtpSettings settings, String subject, List<String> recipients, String content) {
        try {
            JavaMailSenderImpl mailSender = createMailSender(settings);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setTo(recipients.toArray(String[]::new));
            // 发件人显示名称使用系统名称，对齐 Go 的 From: SystemName <SMTPFrom>。
            helper.setFrom(new InternetAddress(settings.getFrom(), settings.getSystemName(), StandardCharsets.UTF_8.name()));
            helper.setSubject(subject == null ? "" : subject);
            helper.setText(content == null ? "" : content, true);
            mailSender.send(message);
        } catch (MessagingException | UnsupportedEncodingException exception) {
            throw new IllegalStateException("Failed to create SMTP notification message", exception);
        }
    }

    JavaMailSenderImpl createMailSender(SmtpSettings settings) {
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost(settings.getServer());
        mailSender.setPort(settings.getPort());
        if (settings.hasAuthentication()) {
            mailSender.setUsername(settings.getAccount());
            mailSender.setPassword(settings.getToken());
        }
        Properties properties = mailSender.getJavaMailProperties();
        properties.put("mail.transport.protocol", "smtp");
        properties.put("mail.smtp.auth", String.valueOf(settings.hasAuthentication()));
        properties.put("mail.smtp.connectiontimeout", "10000");
        properties.put("mail.smtp.timeout", "60000");
        configureTransportSecurity(properties, settings);
        if (settings.isForceAuthLogin()) {
            // Go 的 SMTPForceAuthLogin 对应只尝试 AUTH LOGIN。
            properties.put("mail.smtp.auth.mechanisms", "LOGIN");
        }
        return mailSender;
    }

    private void configureTransportSecurity(Properties properties, SmtpSettings settings) {
        boolean implicitTls = settings.isSslEnabled()
                || (settings.getPort() == 465 && !settings.isStartTlsEnabled());
        properties.put("mail.smtp.ssl.enable", String.valueOf(implicitTls));
        properties.put("mail.smtp.starttls.enable", String.valueOf(!implicitTls && settings.isStartTlsEnabled()));
        properties.put("mail.smtp.starttls.required", String.valueOf(!implicitTls && settings.isStartTlsEnabled()));
        if (settings.isInsecureSkipVerify()) {
            // 管理员显式开启时才信任任意证书，对齐 Go InsecureSkipVerify。
            properties.put("mail.smtp.ssl.trust", "*");
        }
    }
}
