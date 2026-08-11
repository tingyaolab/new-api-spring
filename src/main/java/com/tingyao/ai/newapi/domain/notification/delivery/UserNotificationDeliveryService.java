package com.tingyao.ai.newapi.domain.notification.delivery;

import com.tingyao.ai.newapi.domain.notification.NotificationRateLimitService;
import com.tingyao.ai.newapi.domain.notification.NotificationSettingsParser;
import com.tingyao.ai.newapi.domain.notification.UserNotificationService;
import com.tingyao.ai.newapi.domain.notification.enums.NotificationMethod;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettings;
import com.tingyao.ai.newapi.domain.notification.mail.SmtpNotificationEmailService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 根据用户通知偏好选择实际通道，投递失败不影响主业务流程。 */
@Service
public class UserNotificationDeliveryService implements UserNotificationService {

    private static final Logger log = LoggerFactory.getLogger(UserNotificationDeliveryService.class);

    private final UserRepository userRepository;
    private final NotificationSettingsParser notificationSettingsParser;
    private final NotificationRateLimitService notificationRateLimitService;
    private final NotificationChannelDeliveryService notificationChannelDeliveryService;
    private final SmtpNotificationEmailService smtpNotificationEmailService;

    public UserNotificationDeliveryService(UserRepository userRepository,
                                           NotificationSettingsParser notificationSettingsParser,
                                           NotificationRateLimitService notificationRateLimitService,
                                           NotificationChannelDeliveryService notificationChannelDeliveryService,
                                           SmtpNotificationEmailService smtpNotificationEmailService) {
        this.userRepository = userRepository;
        this.notificationSettingsParser = notificationSettingsParser;
        this.notificationRateLimitService = notificationRateLimitService;
        this.notificationChannelDeliveryService = notificationChannelDeliveryService;
        this.smtpNotificationEmailService = smtpNotificationEmailService;
    }

    @Override
    public void notifyUser(UserNotificationMessage message) {
        if (message == null || message.getUserId() == null) {
            return;
        }
        // 设置和用户邮箱均以数据库记录为准，不能由通知事件携带。
        UserEntity userEntity = userRepository.findById(message.getUserId()).orElse(null);
        if (userEntity == null) {
            return;
        }
        // 与 Go 一致，通道未配置时也会先消耗事件级的频控额度。
        if (!notificationRateLimitService.tryAcquire(message.getUserId(), message.getNotificationType())) {
            log.info("User notification rate limit exceeded, userId={}, type={}",
                    message.getUserId(), message.getNotificationType());
            return;
        }
        // 无效 Setting 会在解析器中降级为邮件方式，保持 Go 的默认行为。
        UserNotificationSettings settings = notificationSettingsParser.parse(userEntity.getSetting());
        try {
            dispatch(userEntity, settings, message);
        } catch (IOException | RuntimeException exception) {
            // 提醒通道不可用不能导致额度结算、通道治理等主链路失败。
            log.warn("User notification delivery failed, userId={}, type={}, method={}, reason={}",
                    message.getUserId(), message.getNotificationType(),
                    settings.getNotificationMethod().getValue(), exception.getMessage());
        }
    }

    private void dispatch(UserEntity userEntity,
                          UserNotificationSettings settings,
                          UserNotificationMessage message) throws IOException {
        NotificationMethod notificationMethod = settings.getNotificationMethod();
        switch (notificationMethod) {
            case EMAIL -> smtpNotificationEmailService.send(userEntity, settings, message);
            case WEBHOOK -> sendWebhook(settings, message);
            case BARK -> sendBark(settings, message);
            case GOTIFY -> sendGotify(settings, message);
        }
    }

    private void sendWebhook(UserNotificationSettings settings, UserNotificationMessage message) throws IOException {
        if (settings.getWebhookUrl() == null || settings.getWebhookUrl().isBlank()) {
            log.info("User notification skipped because webhook URL is missing, userId={}", message.getUserId());
            return;
        }
        notificationChannelDeliveryService.sendWebhook(settings, message);
    }

    private void sendBark(UserNotificationSettings settings, UserNotificationMessage message) throws IOException {
        if (settings.getBarkUrl() == null || settings.getBarkUrl().isBlank()) {
            log.info("User notification skipped because Bark URL is missing, userId={}", message.getUserId());
            return;
        }
        notificationChannelDeliveryService.sendBark(settings, message);
    }

    private void sendGotify(UserNotificationSettings settings, UserNotificationMessage message) throws IOException {
        if (settings.getGotifyUrl() == null || settings.getGotifyUrl().isBlank()
                || settings.getGotifyToken() == null || settings.getGotifyToken().isBlank()) {
            log.info("User notification skipped because Gotify configuration is incomplete, userId={}",
                    message.getUserId());
            return;
        }
        notificationChannelDeliveryService.sendGotify(settings, message);
    }
}
