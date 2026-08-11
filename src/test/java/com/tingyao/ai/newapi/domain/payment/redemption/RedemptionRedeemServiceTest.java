package com.tingyao.ai.newapi.domain.payment.redemption;

import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionRedeemResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedemptionRedeemServiceTest {

    private RedemptionTransactionService redemptionTransactionService;
    private RedemptionLogService redemptionLogService;
    private RedemptionRandomDelayService redemptionRandomDelayService;
    private RedemptionRedeemService redemptionRedeemService;

    @BeforeEach
    void setUp() {
        redemptionTransactionService = mock(RedemptionTransactionService.class);
        redemptionLogService = mock(RedemptionLogService.class);
        redemptionRandomDelayService = mock(RedemptionRandomDelayService.class);
        redemptionRedeemService = new RedemptionRedeemService(
                redemptionTransactionService,
                redemptionLogService,
                redemptionRandomDelayService
        );
    }

    @Test
    void redeemWritesLogAfterSuccessfulTransaction() {
        when(redemptionTransactionService.redeem("key-1", 7))
                .thenReturn(new RedemptionRedeemResult(19, 100));

        int quota = redemptionRedeemService.redeem("key-1", 7);

        assertThat(quota).isEqualTo(100);
        verify(redemptionRandomDelayService).sleepBeforeRedeem();
        verify(redemptionLogService).recordRedeemed(7, 19, 100);
    }

    @Test
    void logFailureDoesNotChangeSuccessfulRedeemResult() {
        when(redemptionTransactionService.redeem("key-1", 7))
                .thenReturn(new RedemptionRedeemResult(19, 100));
        doThrow(new IllegalStateException("log unavailable"))
                .when(redemptionLogService).recordRedeemed(7, 19, 100);

        int quota = redemptionRedeemService.redeem("key-1", 7);

        assertThat(quota).isEqualTo(100);
    }
}
