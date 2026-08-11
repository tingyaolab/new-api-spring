package com.tingyao.ai.newapi.domain.notification.delivery;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.notification.NotificationRateLimitService;
import com.tingyao.ai.newapi.domain.notification.NotificationSettingsParser;
import com.tingyao.ai.newapi.domain.notification.mail.SmtpNotificationEmailService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class UserNotificationDeliveryServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final NotificationRateLimitService notificationRateLimitService = mock(NotificationRateLimitService.class);
    private final NotificationChannelDeliveryService channelDeliveryService = mock(NotificationChannelDeliveryService.class);
    private final SmtpNotificationEmailService smtpNotificationEmailService = mock(SmtpNotificationEmailService.class);
    private final UserNotificationDeliveryService service = new UserNotificationDeliveryService(
            userRepository,
            new NotificationSettingsParser(new ObjectMapper()),
            notificationRateLimitService,
            channelDeliveryService,
            smtpNotificationEmailService
    );

    @Test
    void appliesRateLimitBeforeDispatchingConfiguredWebhook() throws Exception {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(7);
        userEntity.setSetting("{\"notify_type\":\"webhook\",\"webhook_url\":\"https://notify.example.com\"}");
        UserNotificationMessage message = new UserNotificationMessage(7, "quota_exceed", "Quota", "Remaining quota");
        when(userRepository.findById(7)).thenReturn(Optional.of(userEntity));
        when(notificationRateLimitService.tryAcquire(7, "quota_exceed")).thenReturn(true);

        service.notifyUser(message);

        InOrder invocationOrder = inOrder(userRepository, notificationRateLimitService, channelDeliveryService);
        invocationOrder.verify(userRepository).findById(7);
        invocationOrder.verify(notificationRateLimitService).tryAcquire(7, "quota_exceed");
        invocationOrder.verify(channelDeliveryService).sendWebhook(any(), eq(message));
    }

    @Test
    void skipsChannelWhenRateLimitRejectsNotification() {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(7);
        userEntity.setSetting("{\"notify_type\":\"webhook\",\"webhook_url\":\"https://notify.example.com\"}");
        when(userRepository.findById(7)).thenReturn(Optional.of(userEntity));
        when(notificationRateLimitService.tryAcquire(7, "quota_exceed")).thenReturn(false);

        service.notifyUser(new UserNotificationMessage(7, "quota_exceed", "Quota", "Remaining quota"));

        verifyNoInteractions(channelDeliveryService);
    }
}
