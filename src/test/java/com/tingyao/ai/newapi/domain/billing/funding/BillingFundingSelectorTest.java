package com.tingyao.ai.newapi.domain.billing.funding;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.accounting.TokenQuotaService;
import com.tingyao.ai.newapi.domain.billing.accounting.WalletFundingService;
import com.tingyao.ai.newapi.domain.billing.model.BillingFundingReservation;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.trust.BillingTrustPolicy;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionFundingService;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionPreConsumeResult;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BillingFundingSelectorTest {

    private final BillingPreferenceService billingPreferenceService = mock(BillingPreferenceService.class);
    private final WalletFundingService walletFundingService = mock(WalletFundingService.class);
    private final SubscriptionFundingService subscriptionFundingService = mock(SubscriptionFundingService.class);
    private final TokenQuotaService tokenQuotaService = mock(TokenQuotaService.class);
    private final BillingTrustPolicy billingTrustPolicy = mock(BillingTrustPolicy.class);
    private final BillingFundingSelector selector = new BillingFundingSelector(
            billingPreferenceService,
            walletFundingService,
            subscriptionFundingService,
            tokenQuotaService,
            billingTrustPolicy
    );

    @Test
    void subscriptionFirstUsesActiveSubscription() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.SUBSCRIPTION_FIRST);
        when(subscriptionFundingService.hasActiveUserSubscription(1)).thenReturn(true);
        when(subscriptionFundingService.preConsumeUserSubscription("req-1", 1, "gpt-4o", 100))
                .thenReturn(new SubscriptionPreConsumeResult(10, 100, 1000, 200, 2, "Pro"));

        FundingSource fundingSource = selector.reserve(request, 100);

        assertThat(fundingSource.source()).isEqualTo(SubscriptionFundingSource.SOURCE);
        verify(walletFundingService, never()).reserve(1, 10, 100);
        verify(tokenQuotaService).reserve(10, 100);
        verify(subscriptionFundingService, never()).activeSubscriptionsAllowWalletOverflow(1);
    }

    @Test
    void subscriptionFirstFallsBackWalletWhenOverflowAllowed() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.SUBSCRIPTION_FIRST);
        when(subscriptionFundingService.hasActiveUserSubscription(1)).thenReturn(true);
        when(subscriptionFundingService.activeSubscriptionsAllowWalletOverflow(1)).thenReturn(true);
        when(subscriptionFundingService.preConsumeUserSubscription("req-1", 1, "gpt-4o", 100))
                .thenThrow(new BusinessException(ErrorCode.BUSINESS_ERROR, "Subscription quota is insufficient"));
        when(tokenQuotaService.refund(10, 100)).thenReturn(true);

        FundingSource fundingSource = selector.reserve(request, 100);

        assertThat(fundingSource.source()).isEqualTo(WalletFundingSource.SOURCE);
        verify(walletFundingService).reserve(1, 10, 100);
        verify(tokenQuotaService).reserve(10, 100);
        verify(tokenQuotaService).refund(10, 100);
    }

    @Test
    void subscriptionDoesNotPreConsumeWhenTokenQuotaIsInsufficient() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.SUBSCRIPTION_ONLY);
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "Token quota is not enough"))
                .when(tokenQuotaService).reserve(10, 100);

        assertThatThrownBy(() -> selector.reserve(request, 100))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token quota is not enough");

        verify(subscriptionFundingService, never()).preConsumeUserSubscription("req-1", 1, "gpt-4o", 100);
    }

    @Test
    void subscriptionFirstDoesNotFallBackWhenTokenQuotaIsInsufficient() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.SUBSCRIPTION_FIRST);
        when(subscriptionFundingService.hasActiveUserSubscription(1)).thenReturn(true);
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "Token quota is not enough"))
                .when(tokenQuotaService).reserve(10, 100);

        assertThatThrownBy(() -> selector.reserve(request, 100))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token quota is not enough");

        verify(walletFundingService, never()).reserve(1, 10, 100);
        verify(subscriptionFundingService, never()).activeSubscriptionsAllowWalletOverflow(1);
    }

    @Test
    void subscriptionFundingUsesMinimumPreConsumeAmount() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.SUBSCRIPTION_FIRST);
        when(subscriptionFundingService.hasActiveUserSubscription(1)).thenReturn(true);
        when(subscriptionFundingService.preConsumeUserSubscription("req-1", 1, "gpt-4o", 1))
                .thenReturn(new SubscriptionPreConsumeResult(10, 1, 1000, 101, 2, "Pro"));

        FundingSource fundingSource = selector.reserve(request, 0);

        assertThat(fundingSource.source()).isEqualTo(SubscriptionFundingSource.SOURCE);
        assertThat(fundingSource.preConsumedAmount()).isEqualTo(1);
        verify(tokenQuotaService).reserve(10, 1);
        verify(subscriptionFundingService, never()).activeSubscriptionsAllowWalletOverflow(1);
    }

    @Test
    void walletFirstFallsBackSubscriptionWhenWalletInsufficient() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.WALLET_FIRST);
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "User quota is not enough"))
                .when(walletFundingService).reserve(1, 10, 100);
        when(subscriptionFundingService.preConsumeUserSubscription("req-1", 1, "gpt-4o", 100))
                .thenReturn(new SubscriptionPreConsumeResult(10, 100, 1000, 200, 2, "Pro"));

        FundingSource fundingSource = selector.reserve(request, 100);

        assertThat(fundingSource.source()).isEqualTo(SubscriptionFundingSource.SOURCE);
        verify(tokenQuotaService).reserve(10, 100);
        verify(subscriptionFundingService, never()).hasActiveUserSubscription(1);
    }

    @Test
    void walletFirstDoesNotFallBackWhenTokenQuotaIsInsufficient() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.WALLET_FIRST);
        doThrow(new BusinessException(ErrorCode.FORBIDDEN, "Token quota is not enough"))
                .when(walletFundingService).reserve(1, 10, 100);

        assertThatThrownBy(() -> selector.reserve(request, 100))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token quota is not enough");

        verify(subscriptionFundingService, never()).preConsumeUserSubscription("req-1", 1, "gpt-4o", 100);
        verify(subscriptionFundingService, never()).hasActiveUserSubscription(1);
    }

    @Test
    void walletOnlyDoesNotQuerySubscription() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.WALLET_ONLY);

        FundingSource fundingSource = selector.reserve(request, 100);

        assertThat(fundingSource.source()).isEqualTo(WalletFundingSource.SOURCE);
        verify(subscriptionFundingService, never()).hasActiveUserSubscription(1);
        verify(subscriptionFundingService, never()).activeSubscriptionsAllowWalletOverflow(1);
        verify(subscriptionFundingService, never()).preConsumeUserSubscription("req-1", 1, "gpt-4o", 100);
    }

    @Test
    void walletFundingFreezesTrustBypassWhenPolicyAllows() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.WALLET_ONLY);
        when(billingTrustPolicy.shouldBypassWalletPreConsume(request, BigDecimal.valueOf(500000), false)).thenReturn(true);

        BillingFundingReservation reservation = selector.reserveWithTrust(
                request, 100, BigDecimal.valueOf(500000), false);

        assertThat(reservation.isTrustQuotaBypassed()).isTrue();
        assertThat(reservation.getFundingSource().source()).isEqualTo(WalletFundingSource.SOURCE);
        assertThat(reservation.getFundingSource().preConsumedAmount()).isZero();
        verify(walletFundingService, never()).reserve(1, 10, 100);
    }

    @Test
    void taskForcePreConsumeCannotUseTrustBypass() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.WALLET_ONLY);
        when(billingTrustPolicy.shouldBypassWalletPreConsume(request, BigDecimal.valueOf(500000), false)).thenReturn(true);

        BillingFundingReservation reservation = selector.reserveWithTrust(
                request, 100, BigDecimal.valueOf(500000), true);

        assertThat(reservation.isTrustQuotaBypassed()).isFalse();
        verify(walletFundingService).reserve(1, 10, 100);
        verify(billingTrustPolicy, never()).shouldBypassWalletPreConsume(request, BigDecimal.valueOf(500000), false);
    }

    @Test
    void subscriptionOnlyRollsBackTokenWhenNoActiveSubscription() {
        BillingReserveRequest request = request();
        when(billingPreferenceService.resolvePreference(1)).thenReturn(BillingFundingPreference.SUBSCRIPTION_ONLY);
        when(subscriptionFundingService.preConsumeUserSubscription("req-1", 1, "gpt-4o", 100))
                .thenThrow(new BusinessException(ErrorCode.BUSINESS_ERROR, "No active subscription"));
        when(tokenQuotaService.refund(10, 100)).thenReturn(true);

        assertThatThrownBy(() -> selector.reserve(request, 100))
                .isInstanceOf(BusinessException.class)
                .hasMessage("No active subscription");
        verify(walletFundingService, never()).reserve(1, 10, 100);
        verify(tokenQuotaService).reserve(10, 100);
        verify(tokenQuotaService).refund(10, 100);
    }

    private BillingReserveRequest request() {
        return new BillingReserveRequest("req-1", 1, 10, "gpt-4o", "default", null, 100, 200);
    }
}
