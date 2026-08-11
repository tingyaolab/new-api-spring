package com.tingyao.ai.newapi.domain.billing.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.funding.SubscriptionFundingSource;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.notification.NotificationSettingsParser;
import com.tingyao.ai.newapi.domain.notification.UserNotificationService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionPreConsumeResult;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BillingQuotaWarningServiceTest {

    private final OptionService optionService = mock(OptionService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserNotificationService userNotificationService = mock(UserNotificationService.class);
    private final BillingQuotaWarningService billingQuotaWarningService = new BillingQuotaWarningService(
            optionService, userRepository, new NotificationSettingsParser(new ObjectMapper()), userNotificationService);

    @BeforeEach
    void setUpGlobalThreshold() {
        when(optionService.getValue("QuotaRemindThreshold")).thenReturn(Optional.of("1000"));
    }

    @Test
    void notifiesWalletUserWhenRemainingQuotaIsBelowGlobalThreshold() {
        UserEntity userEntity = user(999, null);
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));
        BillingSession billingSession = settledSession(0, 1);

        billingQuotaWarningService.notifyIfQuotaIsLow(billingSession);

        ArgumentCaptor<UserNotificationMessage> messageCaptor = ArgumentCaptor.forClass(UserNotificationMessage.class);
        verify(userNotificationService).notifyUser(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getUserId()).isEqualTo(1);
        assertThat(messageCaptor.getValue().getNotificationType()).isEqualTo("quota_exceed");
        assertThat(messageCaptor.getValue().getContent()).isEqualTo("Remaining quota: 999");
    }

    @Test
    void doesNotNotifyWhenRemainingQuotaEqualsUserThreshold() {
        UserEntity userEntity = user(500, "{\"quota_warning_threshold\":500}");
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));

        billingQuotaWarningService.notifyIfQuotaIsLow(settledSession(0, 1));

        verify(userNotificationService, never()).notifyUser(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void notifiesForFiniteSubscriptionUsingSettledRemainingQuota() {
        UserEntity userEntity = user(100000, "{\"quota_warning_threshold\":100}");
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));
        SubscriptionFundingSource subscriptionFundingSource = mock(SubscriptionFundingSource.class);
        when(subscriptionFundingSource.getPreConsumeResult())
                .thenReturn(new SubscriptionPreConsumeResult(3, 100, 1000, 950, 2, "Pro"));
        BillingSession billingSession = settledSession(100, 90, subscriptionFundingSource);

        billingQuotaWarningService.notifyIfQuotaIsLow(billingSession);

        ArgumentCaptor<UserNotificationMessage> messageCaptor = ArgumentCaptor.forClass(UserNotificationMessage.class);
        verify(userNotificationService).notifyUser(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getContent()).isEqualTo("Remaining quota: 60");
    }

    private UserEntity user(int quota, String setting) {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(1);
        userEntity.setQuota(quota);
        userEntity.setSetting(setting);
        return userEntity;
    }

    private BillingSession settledSession(int reservedQuota, int actualQuota) {
        BillingSession billingSession = new BillingSession(1, 10, snapshot(reservedQuota));
        billingSession.markSettled(actualQuota);
        return billingSession;
    }

    private BillingSession settledSession(int reservedQuota,
                                          int actualQuota,
                                          SubscriptionFundingSource subscriptionFundingSource) {
        BillingSession billingSession = new BillingSession(1, 10, snapshot(reservedQuota), subscriptionFundingSource);
        billingSession.markSettled(actualQuota);
        return billingSession;
    }

    private BillingSnapshot snapshot(int reservedQuota) {
        return new BillingSnapshot(
                "gpt-4o", "default", 100, 200, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.valueOf(500000), reservedQuota);
    }
}
