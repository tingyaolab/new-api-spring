package com.tingyao.ai.newapi.domain.notification;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.config.NotificationProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationRateLimitServiceTest {

    @Test
    void limitsSameUserAndNotificationTypeWithinConfiguredWindow() {
        NewApiProperties newApiProperties = new NewApiProperties();
        NotificationProperties notificationProperties = new NotificationProperties();
        notificationProperties.setLimitCount(2);
        NotificationRateLimitService service = new NotificationRateLimitService(
                newApiProperties,
                notificationProperties,
                Clock.fixed(Instant.parse("2026-07-25T12:00:00Z"), ZoneOffset.UTC),
                null
        );

        assertThat(service.tryAcquire(1, "quota_exceed")).isTrue();
        assertThat(service.tryAcquire(1, "quota_exceed")).isTrue();
        assertThat(service.tryAcquire(1, "quota_exceed")).isFalse();
        assertThat(service.tryAcquire(1, "channel_update")).isTrue();
        assertThat(service.tryAcquire(2, "quota_exceed")).isTrue();
    }
}
