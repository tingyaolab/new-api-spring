package com.tingyao.ai.newapi.domain.channel.test;

import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.billing.model.BillingRatioSnapshot;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChannelTestQuotaCalculatorTest {

    private BillingRatioService billingRatioService;
    private ChannelTestQuotaCalculator calculator;

    @BeforeEach
    void setUp() {
        billingRatioService = mock(BillingRatioService.class);
        calculator = new ChannelTestQuotaCalculator(
                billingRatioService, mock(TieredExpressionEvaluator.class));
    }

    @Test
    void calculateRoundsLikeGoTokenRatioSettlement() {
        BillingRatioSnapshot ratio = mock(BillingRatioSnapshot.class);
        when(ratio.getCompletionRatio()).thenReturn(new BigDecimal("1.5"));
        when(ratio.getModelRatio()).thenReturn(new BigDecimal("1.1"));
        when(billingRatioService.resolve("gpt-test", "default")).thenReturn(ratio);

        int quota = calculator.calculate("gpt-test", 3, 1);

        assertThat(quota).isEqualTo(6);
    }

    @Test
    void calculateTruncatesFixedPriceLikeGoIntegerConversion() {
        BillingRatioSnapshot ratio = mock(BillingRatioSnapshot.class);
        when(ratio.isUsePrice()).thenReturn(true);
        when(ratio.getModelPrice()).thenReturn(new BigDecimal("0.000003"));
        when(ratio.getQuotaPerUnit()).thenReturn(BigDecimal.valueOf(500_000));
        when(billingRatioService.resolve("fixed-test", "default")).thenReturn(ratio);

        int quota = calculator.calculate("fixed-test", 0, 0);

        assertThat(quota).isEqualTo(1);
    }
}
