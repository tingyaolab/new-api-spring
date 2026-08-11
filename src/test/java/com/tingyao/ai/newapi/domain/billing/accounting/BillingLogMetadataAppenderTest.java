package com.tingyao.ai.newapi.domain.billing.accounting;

import com.tingyao.ai.newapi.domain.billing.funding.FundingSource;
import com.tingyao.ai.newapi.domain.billing.funding.SubscriptionFundingSource;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.QuotaClamp;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionFundingService;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionPreConsumeResult;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BillingLogMetadataAppenderTest {

    private final BillingLogMetadataAppender appender = new BillingLogMetadataAppender();

    @Test
    void appendsSettledSubscriptionMetadata() {
        SubscriptionFundingService subscriptionFundingService = mock(SubscriptionFundingService.class);
        when(subscriptionFundingService.preConsumeUserSubscription("request-1", 1, "gpt-4o", 100))
                .thenReturn(new SubscriptionPreConsumeResult(9, 100, 1000, 300, 2, "Pro"));
        SubscriptionFundingSource fundingSource = new SubscriptionFundingSource(
                subscriptionFundingService, "request-1", 1, "gpt-4o", 100);
        fundingSource.preConsume(100);
        BillingSession billingSession = new BillingSession(1, 10, snapshot(100), fundingSource);
        billingSession.markSettled(150);
        Map<String, Object> other = new LinkedHashMap<>();

        appender.append(other, billingSession);

        assertThat(other).containsEntry("billing_source", "subscription")
                .containsEntry("subscription_id", 9)
                .containsEntry("subscription_pre_consumed", 100L)
                .containsEntry("subscription_post_delta", 50L)
                .containsEntry("subscription_plan_id", 2)
                .containsEntry("subscription_plan_title", "Pro")
                .containsEntry("subscription_consumed", 150L)
                .containsEntry("subscription_total", 1000L)
                .containsEntry("subscription_used", 350L)
                .containsEntry("subscription_remain", 650L)
                .containsEntry("wallet_quota_deducted", 0);
    }

    @Test
    void onlyAppendsSourceForWalletFunding() {
        FundingSource fundingSource = mock(FundingSource.class);
        when(fundingSource.source()).thenReturn("wallet");
        Map<String, Object> other = new LinkedHashMap<>();

        appender.append(other, new BillingSession(1, 10, snapshot(100), fundingSource));

        assertThat(other).containsExactly(Map.entry("billing_source", "wallet"));
    }

    @Test
    void appendsQuotaSaturationUnderAdminInfoWithoutFundingSource() {
        BillingSession billingSession = new BillingSession(1, 10, snapshot(100));
        billingSession.noteQuotaClamp(new QuotaClamp(
                "QuotaFromDecimal", QuotaClamp.OVERFLOW, new BigDecimal("2147483648"), Integer.MAX_VALUE));
        Map<String, Object> other = new LinkedHashMap<>();

        appender.append(other, billingSession);

        assertThat(other).containsKey("admin_info");
        @SuppressWarnings("unchecked")
        Map<String, Object> adminInfo = (Map<String, Object>) other.get("admin_info");
        @SuppressWarnings("unchecked")
        Map<String, Object> saturation = (Map<String, Object>) adminInfo.get("quota_saturation");
        assertThat(saturation).containsEntry("op", "QuotaFromDecimal")
                .containsEntry("kind", QuotaClamp.OVERFLOW)
                .containsEntry("clamped", Integer.MAX_VALUE);
    }

    @Test
    void appendsTieredMatchedAndCrossedTierMetadata() {
        BillingSession billingSession = new BillingSession(
                1, 10, tieredSnapshot(100), null,
                com.tingyao.ai.newapi.domain.billing.model.TieredRequestInput.empty(), "normal");
        billingSession.noteMatchedTier("fast");
        Map<String, Object> other = new LinkedHashMap<>();

        appender.append(other, billingSession);

        assertThat(other).containsEntry("billing_mode", "tiered_expr")
                .containsEntry("estimated_tier", "normal")
                .containsEntry("matched_tier", "fast")
                .containsEntry("crossed_tier", true);
    }

    private BillingSnapshot snapshot(int reservedQuota) {
        return new BillingSnapshot(
                "gpt-4o",
                "default",
                100,
                200,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.valueOf(500000),
                reservedQuota
        );
    }

    private BillingSnapshot tieredSnapshot(int reservedQuota) {
        return new BillingSnapshot(
                "tiered-model", "default", null, 100, 200,
                BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("1.25"), new BigDecimal("1.25"), new BigDecimal("2"),
                BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE,
                false, false, false, BigDecimal.ZERO, true,
                "tier(\"normal\", p)", 0, BigDecimal.valueOf(500000), reservedQuota);
    }
}
