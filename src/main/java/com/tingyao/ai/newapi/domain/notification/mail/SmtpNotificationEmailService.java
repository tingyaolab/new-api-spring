package com.tingyao.ai.newapi.domain.notification.mail;

import com.tingyao.ai.newapi.domain.notification.delivery.NotificationContentRenderer;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettings;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 选择收件人并将用户通知转为 SMTP HTML 邮件。 */
@Service
public class SmtpNotificationEmailService {

    private static final Logger log = LoggerFactory.getLogger(SmtpNotificationEmailService.class);

    private final SmtpSettingsResolver smtpSettingsResolver;
    private final SmtpMailGateway smtpMailGateway;
    private final NotificationContentRenderer notificationContentRenderer;

    public SmtpNotificationEmailService(SmtpSettingsResolver smtpSettingsResolver,
                                        SmtpMailGateway smtpMailGateway,
                                        NotificationContentRenderer notificationContentRenderer) {
        this.smtpSettingsResolver = smtpSettingsResolver;
        this.smtpMailGateway = smtpMailGateway;
        this.notificationContentRenderer = notificationContentRenderer;
    }

    /** 优先使用通知邮箱，空值时回退账户主邮箱。 */
    public void send(UserEntity userEntity,
                     UserNotificationSettings settings,
                     UserNotificationMessage message) {
        String receiver = resolveReceiver(userEntity, settings);
        if (receiver.isBlank()) {
            log.info("User notification skipped because email is missing, userId={}", message.getUserId());
            return;
        }
        // Go SendEmail 支持使用分号分隔多个收件人。
        List<String> recipients = splitRecipients(receiver);
        // 邮件正文使用与 Bark、Gotify 相同的 {{value}} 渲染规则。
        smtpMailGateway.send(
                smtpSettingsResolver.resolve(),
                message.getTitle(),
                recipients,
                notificationContentRenderer.render(message)
        );
    }

    private String resolveReceiver(UserEntity userEntity, UserNotificationSettings settings) {
        if (settings.getNotificationEmail() != null && !settings.getNotificationEmail().isBlank()) {
            return settings.getNotificationEmail();
        }
        return userEntity.getEmail() == null ? "" : userEntity.getEmail();
    }

    private List<String> splitRecipients(String receiver) {
        List<String> recipients = Arrays.stream(receiver.split(";"))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
        if (recipients.isEmpty()) {
            throw new IllegalStateException("SMTP recipient is invalid");
        }
        return recipients;
    }
}
