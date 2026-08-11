package com.tingyao.ai.newapi.domain.billing.calculation;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.model.AudioQuotaRequest;
import com.tingyao.ai.newapi.domain.billing.model.TextQuotaRequest;
import com.tingyao.ai.newapi.domain.billing.model.QuotaCalculationResult;
import com.tingyao.ai.newapi.domain.billing.model.QuotaClamp;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BillingQuotaCalculatorTest {

    private final BillingQuotaCalculator calculator = new BillingQuotaCalculator();

    @Test
    void calculatePreConsumedTextQuotaUsesGoRatioFormula() {
        assertThat(calculator.calculatePreConsumedTextQuota(
                100,
                50,
                new BigDecimal("2"),
                new BigDecimal("1.5")
        )).isEqualTo(450);
    }

    @Test
    void calculateTextQuotaUsesCompletionAndCacheRatios() {
        TextQuotaRequest request = new TextQuotaRequest(
                100,
                20,
                10,
                5,
                0,
                0,
                new BigDecimal("2"),
                new BigDecimal("1.5"),
                new BigDecimal("3"),
                new BigDecimal("0.5"),
                new BigDecimal("1.25")
        );

        assertThat(calculator.calculateTextQuota(request)).isEqualTo(469);
    }

    @Test
    void calculateTextQuotaUsesSplitClaudeCacheCreationRatios() {
        TextQuotaRequest request = new TextQuotaRequest(
                1000,
                200,
                100,
                50,
                10,
                20,
                0,
                0,
                "anthropic",
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("2"),
                new BigDecimal("0.1"),
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2")
        );

        assertThat(calculator.calculateTextQuota(request)).isEqualTo(1488);
    }

    @Test
    void calculateTextQuotaInfersOpenRouterClaudeCacheCreationFromCost() {
        TextQuotaRequest request = new TextQuotaRequest(
                2604,
                383,
                2432,
                0,
                0,
                0,
                0,
                0,
                0,
                "anthropic",
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("0.1"),
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                BigDecimal.ONE,
                BigDecimal.ZERO,
                BigDecimal.valueOf(500000),
                new BigDecimal("0.0016464"),
                20
        );

        // 最终 823.2 按 Go decimal.Round(0) 结算为 823。
        assertThat(calculator.calculateTextQuota(request)).isEqualTo(823);
    }

    @Test
    void calculateTextQuotaUsesImageRatio() {
        TextQuotaRequest request = new TextQuotaRequest(
                100,
                0,
                0,
                0,
                0,
                0,
                20,
                0,
                0,
                null,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                new BigDecimal("2"),
                BigDecimal.ZERO,
                BigDecimal.valueOf(500000),
                null,
                null
        );

        assertThat(calculator.calculateTextQuota(request)).isEqualTo(120);
    }

    @Test
    void calculateTextQuotaUsesGeminiInputAudioPrice() {
        TextQuotaRequest request = new TextQuotaRequest(
                2000,
                0,
                0,
                0,
                0,
                0,
                0,
                1000,
                0,
                null,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.valueOf(500000),
                null,
                null
        );

        assertThat(calculator.calculateTextQuota(request)).isEqualTo(1500);
    }

    @Test
    void calculateTextQuotaKeepsTextBillingWhenAudioRatioIsNotConfigured() {
        TextQuotaRequest request = new TextQuotaRequest(
                100,
                50,
                0,
                0,
                0,
                0,
                0,
                10,
                20,
                null,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("2"),
                BigDecimal.ONE,
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                BigDecimal.ONE,
                BigDecimal.ZERO,
                new BigDecimal("3"),
                new BigDecimal("4"),
                false,
                false,
                BigDecimal.valueOf(500000),
                null,
                null
        );

        assertThat(calculator.calculateTextQuota(request)).isEqualTo(200);
    }

    @Test
    void calculateTextQuotaUsesAudioRatiosWhenConfigured() {
        TextQuotaRequest request = new TextQuotaRequest(
                100,
                50,
                0,
                0,
                0,
                0,
                0,
                10,
                20,
                null,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("2"),
                BigDecimal.ONE,
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                BigDecimal.ONE,
                BigDecimal.ZERO,
                new BigDecimal("3"),
                new BigDecimal("4"),
                true,
                true,
                BigDecimal.valueOf(500000),
                null,
                null
        );

        assertThat(calculator.calculateTextQuota(request)).isEqualTo(420);
    }

    @Test
    void calculateAudioQuotaUsesGoAudioEndpointFormula() {
        AudioQuotaRequest request = new AudioQuotaRequest(
                100,
                40,
                10,
                20,
                new BigDecimal("2"),
                new BigDecimal("1.5"),
                new BigDecimal("3"),
                new BigDecimal("4"),
                new BigDecimal("5")
        );

        assertThat(calculator.calculateAudioQuota(request)).isEqualTo(1980);
    }

    @Test
    void calculateAudioQuotaReturnsOneWhenRatioIsNonZeroAndNoTokens() {
        AudioQuotaRequest request = new AudioQuotaRequest(
                0,
                0,
                0,
                0,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE
        );

        assertThat(calculator.calculateAudioQuota(request)).isEqualTo(1);
    }

    @Test
    void calculateTextQuotaRejectsZeroPromptTokens() {
        assertThatThrownBy(() -> calculator.calculateTextQuota(new TextQuotaRequest(
                0,
                50,
                0,
                0,
                0,
                0,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("1.25")
        )))
                .isInstanceOf(BusinessException.class)
                .hasMessage("promptTokens must be estimated before billing");
    }

    @Test
    void quotaFromDecimalUsesHalfUpRounding() {
        assertThat(calculator.quotaFromDecimal(new BigDecimal("100.4"))).isEqualTo(100);
        assertThat(calculator.quotaFromDecimal(new BigDecimal("100.5"))).isEqualTo(101);
        assertThat(calculator.quotaFromDecimal(new BigDecimal("100.9"))).isEqualTo(101);
    }

    @Test
    void checkedDecimalConversionSaturatesAndReturnsAuditMarker() {
        QuotaCalculationResult result = calculator.quotaFromDecimalChecked(
                BigDecimal.valueOf(Integer.MAX_VALUE).add(BigDecimal.TEN));

        assertThat(result.getQuota()).isEqualTo(Integer.MAX_VALUE);
        assertThat(result.getClamp()).isNotNull();
        assertThat(result.getClamp().getOperation()).isEqualTo("QuotaFromDecimal");
        assertThat(result.getClamp().getKind()).isEqualTo(QuotaClamp.OVERFLOW);
        assertThat(result.getClamp().getClamped()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void strictDecimalConversionRejectsSaturation() {
        assertThatThrownBy(() -> calculator.quotaFromDecimal(BigDecimal.valueOf(Integer.MAX_VALUE)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Quota value is too large");
    }

    @Test
    void checkedAddRejectsOverflow() {
        assertThatThrownBy(() -> calculator.checkedAdd(Integer.MAX_VALUE, 1))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Quota value is too large");
    }

    @Test
    void checkedSubtractRejectsNegativeResult() {
        assertThatThrownBy(() -> calculator.checkedSubtract(1, 2))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Quota result must not be negative");
    }
}
