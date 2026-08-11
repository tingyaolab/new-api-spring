package com.tingyao.ai.newapi.domain.billing.accounting;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.billing.calculation.ToolSurchargeService;
import com.tingyao.ai.newapi.domain.billing.funding.BillingFundingSelector;
import com.tingyao.ai.newapi.domain.billing.funding.FundingSource;
import com.tingyao.ai.newapi.domain.billing.model.BillingFundingReservation;
import com.tingyao.ai.newapi.domain.billing.model.BillingRatioSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.TaskBillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.notification.BillingQuotaWarningService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class BillingSessionServiceTest {

    private final BillingQuotaCalculator calculator = new BillingQuotaCalculator();
    private final BillingRatioService billingRatioService = mock(BillingRatioService.class);
    private final WalletFundingService walletFundingService = mock(WalletFundingService.class);
    private final BillingFundingSelector billingFundingSelector = mock(BillingFundingSelector.class);
    private final ToolSurchargeService toolSurchargeService = mock(ToolSurchargeService.class);
    private final TokenQuotaService tokenQuotaService = mock(TokenQuotaService.class);
    private final BillingQuotaWarningService billingQuotaWarningService = mock(BillingQuotaWarningService.class);
    private final BillingSessionService billingSessionService = new BillingSessionService(
            calculator,
            billingRatioService,
            walletFundingService,
            billingFundingSelector,
            toolSurchargeService,
            new TieredExpressionEvaluator(),
            tokenQuotaService,
            billingQuotaWarningService
    );

    @BeforeEach
    void setUpFundingSelector() {
        org.mockito.Mockito.when(billingFundingSelector.reserveWithTrust(
                        any(BillingReserveRequest.class), anyInt(), any(BigDecimal.class), anyBoolean()))
                .thenAnswer(invocation -> {
                    BillingReserveRequest request = invocation.getArgument(0);
                    int reservedQuota = invocation.getArgument(1);
                    walletFundingService.reserve(request.getUserId(), request.getTokenId(), reservedQuota);
                    FundingSource fundingSource = mock(FundingSource.class);
                    org.mockito.Mockito.when(fundingSource.preConsumedAmount()).thenReturn(reservedQuota);
                    return new BillingFundingReservation(fundingSource, false);
                });
    }

    @Test
    void reserveCreatesSessionAfterWalletReserve() {
        BillingReserveRequest request = new BillingReserveRequest(1, 10, "gpt-4o", "default", 100, 200);
        org.mockito.Mockito.when(billingRatioService.resolve("gpt-4o", "default"))
                .thenReturn(ratioSnapshot());

        BillingSession session = billingSessionService.reserve(request);

        assertThat(session.getSnapshot().getReservedQuota()).isEqualTo(300);
        verify(walletFundingService).reserve(1, 10, 300);
    }

    @Test
    void reserveUsesModelAndGroupRatioWithoutQuotaPerUnit() {
        BillingReserveRequest request = new BillingReserveRequest(1, 10, "gpt-4o", "vip", 100, 200);
        org.mockito.Mockito.when(billingRatioService.resolve("gpt-4o", "vip"))
                .thenReturn(new BillingRatioSnapshot(
                        new BigDecimal("2"),
                        new BigDecimal("1.5"),
                        new BigDecimal("250000")
                ));

        BillingSession session = billingSessionService.reserve(request);

        assertThat(session.getSnapshot().getReservedQuota()).isEqualTo(900);
        verify(walletFundingService).reserve(1, 10, 900);
    }

    @Test
    void reserveFreezesTrustBypassAndSettlesActualQuota() {
        BillingReserveRequest request = new BillingReserveRequest(1, 10, "gpt-4o", "default", 100, 200);
        FundingSource fundingSource = mock(FundingSource.class);
        org.mockito.Mockito.when(fundingSource.preConsumedAmount()).thenReturn(0);
        org.mockito.Mockito.when(billingRatioService.resolve("gpt-4o", "default")).thenReturn(ratioSnapshot());
        org.mockito.Mockito.when(billingFundingSelector.reserveWithTrust(
                        any(BillingReserveRequest.class), anyInt(), any(BigDecimal.class), anyBoolean()))
                .thenReturn(new BillingFundingReservation(fundingSource, true));

        BillingSession session = billingSessionService.reserve(request);
        billingSessionService.settle(session, 450);

        assertThat(session.getSnapshot().isTrustQuotaBypassed()).isTrue();
        assertThat(session.getSnapshot().getReservedQuota()).isZero();
        verify(fundingSource).settle(450);
    }

    @Test
    void reserveUsesFixedModelPriceWhenConfigured() {
        BillingReserveRequest request = new BillingReserveRequest(1, 10, "fixed-model", "vip", 100, 200);
        org.mockito.Mockito.when(billingRatioService.resolve("fixed-model", "vip"))
                .thenReturn(new BillingRatioSnapshot(
                        BigDecimal.ZERO,
                        new BigDecimal("1.5"),
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        new BigDecimal("1.25"),
                        new BigDecimal("1.25"),
                        new BigDecimal("2"),
                        BigDecimal.ONE,
                        BigDecimal.ZERO,
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        false,
                        false,
                        true,
                        new BigDecimal("0.002"),
                        BigDecimal.valueOf(500000)
                ));

        BillingSession session = billingSessionService.reserve(request);

        assertThat(session.getSnapshot().getReservedQuota()).isEqualTo(1500);
        assertThat(session.getSnapshot().isUsePrice()).isTrue();
        verify(walletFundingService).reserve(1, 10, 1500);
    }

    @Test
    void reserveAppliesValidatedFixedPriceMultiplier() {
        BillingReserveRequest request = new BillingReserveRequest(
                "image-request", 1, 10, "fixed-model", "vip", 41, 0, 1, 0, BigDecimal.valueOf(3)
        );
        org.mockito.Mockito.when(billingRatioService.resolve("fixed-model", "vip"))
                .thenReturn(fixedRatioSnapshot());

        BillingSession session = billingSessionService.reserve(request);

        assertThat(session.getSnapshot().getReservedQuota()).isEqualTo(4500);
        verify(walletFundingService).reserve(1, 10, 4500);
    }

    @Test
    void reserveTaskAppliesAdapterRatiosToFixedModelPrice() {
        TaskBillingReserveRequest request = new TaskBillingReserveRequest(
                "task-request", 1, 10, "veo", "vip", 24, Map.of("seconds", 8D, "resolution", 1.5D));
        org.mockito.Mockito.when(billingRatioService.resolve("veo", "vip")).thenReturn(fixedRatioSnapshot());

        BillingSession session = billingSessionService.reserveTask(request);

        assertThat(session.getSnapshot().getReservedQuota()).isEqualTo(18000);
        verify(walletFundingService).reserve(1, 10, 18000);
    }

    @Test
    void reserveTaskRejectsNonFixedPriceModel() {
        TaskBillingReserveRequest request = new TaskBillingReserveRequest(
                "task-request", 1, 10, "ratio-model", "default", 24, Map.of("seconds", 8D));
        org.mockito.Mockito.when(billingRatioService.resolve("ratio-model", "default")).thenReturn(ratioSnapshot());

        assertThatThrownBy(() -> billingSessionService.reserveTask(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("fixed model price");
    }

    @Test
    void reserveFreezesToolSurchargeButDoesNotPreConsumeIt() {
        BillingReserveRequest request = new BillingReserveRequest(1, 10, "gpt-4o-mini", "default", null, 1, 100, 200);
        org.mockito.Mockito.when(billingRatioService.resolve("gpt-4o-mini", "default"))
                .thenReturn(ratioSnapshot());
        org.mockito.Mockito.when(toolSurchargeService.calculateWebSearchPreviewSurcharge(
                "gpt-4o-mini",
                1,
                BigDecimal.ONE,
                BigDecimal.valueOf(500000)
        )).thenReturn(12500);

        BillingSession session = billingSessionService.reserve(request);

        assertThat(session.getSnapshot().getReservedQuota()).isEqualTo(300);
        assertThat(session.getSnapshot().getToolCallSurchargeQuota()).isEqualTo(12500);
        verify(walletFundingService).reserve(1, 10, 300);
    }

    @Test
    void reserveUsesTieredExpressionBeforePriceAndRatio() {
        BillingReserveRequest request = new BillingReserveRequest(1, 10, "tiered-model", "default", 1000, 200);
        org.mockito.Mockito.when(billingRatioService.resolve("tiered-model", "default"))
                .thenReturn(new BillingRatioSnapshot(
                        BigDecimal.ZERO,
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        new BigDecimal("1.25"),
                        new BigDecimal("1.25"),
                        new BigDecimal("2"),
                        BigDecimal.ONE,
                        BigDecimal.ZERO,
                        BigDecimal.ONE,
                        BigDecimal.ONE,
                        false,
                        false,
                        false,
                        BigDecimal.ZERO,
                        true,
                        "p * 2 + c * 4",
                        BigDecimal.valueOf(500000)
                ));

        BillingSession session = billingSessionService.reserve(request);

        assertThat(session.getSnapshot().getReservedQuota()).isEqualTo(1400);
        assertThat(session.getSnapshot().isUseTieredExpression()).isTrue();
        verify(walletFundingService).reserve(1, 10, 1400);
    }

    @Test
    void settleRefundsDifferenceWhenActualQuotaIsLower() {
        BillingSession session = session(300);

        billingSessionService.settle(session, 120);

        assertThat(session.isSettled()).isTrue();
        assertThat(session.getActualQuota()).isEqualTo(120);
        verify(walletFundingService).refund(1, 10, 180);
    }

    @Test
    void settleReservesDifferenceWhenActualQuotaIsHigher() {
        BillingSession session = session(300);

        billingSessionService.settle(session, 450);

        assertThat(session.isSettled()).isTrue();
        assertThat(session.getActualQuota()).isEqualTo(450);
        verify(walletFundingService).reserve(1, 10, 150);
        verify(billingQuotaWarningService).notifyIfQuotaIsLow(session);
    }

    @Test
    void repeatedSettleDoesNotChargeAgain() {
        BillingSession session = session(300);

        billingSessionService.settle(session, 450);
        billingSessionService.settle(session, 450);

        verify(walletFundingService, times(1)).reserve(1, 10, 150);
    }

    @Test
    void refundReturnsReservedQuotaOnce() {
        BillingSession session = session(300);

        billingSessionService.refund(session);
        billingSessionService.refund(session);

        assertThat(session.isRefunded()).isTrue();
        verify(walletFundingService, times(1)).refund(1, 10, 300);
    }

    @Test
    void settleSubscriptionAdjustsTokenQuotaAfterFundingSettlement() {
        FundingSource subscriptionFundingSource = subscriptionFundingSource();
        BillingSession session = session(300, subscriptionFundingSource);
        org.mockito.Mockito.when(tokenQuotaService.adjustAfterFundingSettled(10, 150)).thenReturn(true);

        billingSessionService.settle(session, 450);

        verify(subscriptionFundingSource).settle(150);
        verify(tokenQuotaService).adjustAfterFundingSettled(10, 150);
        assertThat(session.isSettled()).isTrue();
    }

    @Test
    void refundSubscriptionReturnsFrozenTokenQuota() {
        FundingSource subscriptionFundingSource = subscriptionFundingSource();
        BillingSession session = session(300, subscriptionFundingSource);
        org.mockito.Mockito.when(tokenQuotaService.refund(10, 300)).thenReturn(true);

        billingSessionService.refund(session);

        verify(subscriptionFundingSource).refund();
        verify(tokenQuotaService).refund(10, 300);
        assertThat(session.isRefunded()).isTrue();
    }

    @Test
    void settleAfterRefundIsRejected() {
        BillingSession session = session(300);

        billingSessionService.refund(session);

        assertThatThrownBy(() -> billingSessionService.settle(session, 100))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Billing session is already refunded");
        verify(walletFundingService, never()).reserve(1, 10, 100);
    }

    private BillingSession session(int reservedQuota) {
        BillingSnapshot snapshot = new BillingSnapshot(
                "gpt-4o",
                "default",
                100,
                200,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.valueOf(500000),
                reservedQuota
        );
        return new BillingSession(1, 10, snapshot);
    }

    private BillingSession session(int reservedQuota, FundingSource fundingSource) {
        BillingSnapshot snapshot = new BillingSnapshot(
                "gpt-4o",
                "default",
                100,
                200,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.valueOf(500000),
                reservedQuota
        );
        return new BillingSession(1, 10, snapshot, fundingSource);
    }

    private FundingSource subscriptionFundingSource() {
        FundingSource fundingSource = mock(FundingSource.class);
        org.mockito.Mockito.when(fundingSource.source()).thenReturn("subscription");
        return fundingSource;
    }

    private BillingRatioSnapshot ratioSnapshot() {
        return new BillingRatioSnapshot(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.valueOf(500000));
    }

    private BillingRatioSnapshot fixedRatioSnapshot() {
        return new BillingRatioSnapshot(
                BigDecimal.ZERO, new BigDecimal("1.5"), BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("1.25"), new BigDecimal("1.25"), new BigDecimal("2"), BigDecimal.ONE,
                BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, false, false, true,
                new BigDecimal("0.002"), BigDecimal.valueOf(500000));
    }
}
