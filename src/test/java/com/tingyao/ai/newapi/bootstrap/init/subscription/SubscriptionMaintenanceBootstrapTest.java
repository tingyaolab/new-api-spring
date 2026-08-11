package com.tingyao.ai.newapi.bootstrap.init.subscription;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.subscription.lifecycle.SubscriptionLifecycleService;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionMaintenanceBootstrapTest {

    @Test
    void runOnceProcessesFullBatchesAndCleansPreConsumeRecords() {
        SubscriptionLifecycleService lifecycleService = mock(SubscriptionLifecycleService.class);
        when(lifecycleService.expireDueSubscriptions(300)).thenReturn(300, 1);
        when(lifecycleService.resetDueSubscriptions(300)).thenReturn(0);
        SubscriptionMaintenanceBootstrap bootstrap = bootstrap(lifecycleService);

        bootstrap.runSubscriptionMaintenanceOnce();

        verify(lifecycleService, times(2)).expireDueSubscriptions(300);
        verify(lifecycleService).resetDueSubscriptions(300);
        verify(lifecycleService).cleanupPreConsumeRecords(7L * 24 * 60 * 60);
    }

    @Test
    void runOnceStopsBeforeResetAndCleanupWhenExpirationFails() {
        SubscriptionLifecycleService lifecycleService = mock(SubscriptionLifecycleService.class);
        when(lifecycleService.expireDueSubscriptions(300)).thenThrow(new IllegalStateException("database error"));
        SubscriptionMaintenanceBootstrap bootstrap = bootstrap(lifecycleService);

        try {
            bootstrap.runSubscriptionMaintenanceOnce();
        } catch (IllegalStateException ignored) {
            // 由定时循环的安全包装器记录并吞掉异常。
        }

        verify(lifecycleService, never()).resetDueSubscriptions(300);
        verify(lifecycleService, never()).cleanupPreConsumeRecords(7L * 24 * 60 * 60);
    }

    private SubscriptionMaintenanceBootstrap bootstrap(SubscriptionLifecycleService lifecycleService) {
        NewApiProperties properties = new NewApiProperties();
        properties.getSystemTask().setMasterNode(true);
        Clock clock = Clock.fixed(Instant.ofEpochSecond(2_000L), ZoneOffset.UTC);
        return new SubscriptionMaintenanceBootstrap(properties, lifecycleService, clock);
    }
}
