package com.tingyao.ai.newapi.domain.task.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.accounting.WalletFundingService;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionFundingService;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskRefundServiceTest {

    @Test
    void refundsWalletAndWritesTaskRefundLog() {
        WalletFundingService walletFundingService = mock(WalletFundingService.class);
        SubscriptionFundingService subscriptionFundingService = mock(SubscriptionFundingService.class);
        TokenRepository tokenRepository = mock(TokenRepository.class);
        LogRepository logRepository = mock(LogRepository.class);
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        TaskRefundService service = service(walletFundingService, subscriptionFundingService, tokenRepository, logRepository);

        service.refundOnFailure(task("{\"billing_source\":\"wallet\",\"token_id\":12}"), "upstream failed");

        verify(walletFundingService).refund(7, 12, 100);
        ArgumentCaptor<LogEntity> logCaptor = ArgumentCaptor.forClass(LogEntity.class);
        verify(logRepository).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().getType()).isEqualTo(6);
        assertThat(logCaptor.getValue().getQuota()).isEqualTo(100);
        assertThat(logCaptor.getValue().getOther()).contains("task_demo").contains("upstream failed");
    }

    @Test
    void refundsSubscriptionAndTokenQuotaSeparately() {
        WalletFundingService walletFundingService = mock(WalletFundingService.class);
        SubscriptionFundingService subscriptionFundingService = mock(SubscriptionFundingService.class);
        TokenRepository tokenRepository = mock(TokenRepository.class);
        LogRepository logRepository = mock(LogRepository.class);
        when(tokenRepository.refundQuota(12, 100)).thenReturn(true);
        TaskRefundService service = service(walletFundingService, subscriptionFundingService, tokenRepository, logRepository);

        service.refundOnFailure(task("{\"billing_source\":\"subscription\",\"subscription_id\":31,\"token_id\":12}"), "timed out");

        verify(subscriptionFundingService).postConsumeUserSubscriptionDelta(31, -100L);
        verify(tokenRepository).refundQuota(12, 100);
    }

    private TaskRefundService service(WalletFundingService walletFundingService,
                                      SubscriptionFundingService subscriptionFundingService,
                                      TokenRepository tokenRepository,
                                      LogRepository logRepository) {
        return new TaskRefundService(
                new TaskFundingAdjustmentService(walletFundingService, subscriptionFundingService, tokenRepository),
                logRepository,
                new ObjectMapper(),
                Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC));
    }

    private TaskEntity task(String privateData) {
        TaskEntity task = new TaskEntity();
        task.setTaskId("task_demo");
        task.setUserId(7);
        task.setChannelId(88);
        task.setQuota(100);
        task.setGroup("default");
        task.setPrivateData(privateData);
        return task;
    }
}
