package com.tingyao.ai.newapi.domain.billing.calculation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.model.BillingRatioSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.PricingRatioSnapshot;
import com.tingyao.ai.newapi.domain.model.matching.ModelNameMatchingNormalizer;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.systemsetting.DefaultModelRatioProvider;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BillingRatioServiceTest {

    private final OptionService optionService = mock(OptionService.class);
    private final DefaultModelRatioProvider defaultModelRatioProvider = mock(DefaultModelRatioProvider.class);
    private final BillingRatioService billingRatioService = new BillingRatioService(
            optionService,
            new BillingDisplaySettingService(optionService),
            defaultModelRatioProvider,
            new ObjectMapper(),
            new ModelNameMatchingNormalizer()
    );

    @Test
    void hasModelBillingConfigRecognizesPriceRatioAndTieredExpression() {
        when(optionService.getValue("ModelPrice")).thenReturn(Optional.of("{\"priced-model\":0}"));
        when(optionService.getValue("ModelRatio")).thenReturn(Optional.of("{\"gemini-2.5-flash-thinking-*\":1}"));
        when(optionService.getValue("billing_setting.billing_mode"))
                .thenReturn(Optional.of("{\"tiered-model\":\"tiered_expr\",\"blank-expression\":\"tiered_expr\"}"));
        when(optionService.getValue("billing_setting.billing_expr"))
                .thenReturn(Optional.of("{\"tiered-model\":\"p + c\",\"blank-expression\":\"  \"}"));

        assertThat(billingRatioService.hasModelBillingConfig("priced-model")).isTrue();
        assertThat(billingRatioService.hasModelBillingConfig("gemini-2.5-flash-thinking-1024")).isTrue();
        assertThat(billingRatioService.hasModelBillingConfig("tiered-model")).isTrue();
        assertThat(billingRatioService.hasModelBillingConfig("blank-expression")).isFalse();
        assertThat(billingRatioService.hasModelBillingConfig("unpriced-model")).isFalse();
    }

    @Test
    void hasModelBillingConfigSupportsCompactWildcard() {
        when(optionService.getValue("ModelPrice")).thenReturn(Optional.of("{\"*-openai-compact\":1}"));
        when(optionService.getValue("ModelRatio")).thenReturn(Optional.of("{}"));
        when(defaultModelRatioProvider.getDefaultModelRatioJson()).thenReturn("{}");
        when(optionService.getValue("billing_setting.billing_mode")).thenReturn(Optional.of("{}"));

        assertThat(billingRatioService.hasModelBillingConfig("gpt-4.1-openai-compact")).isTrue();
    }

    @Test
    void resolvePricingRatioPrefersFixedPriceAndOmitsUnconfiguredOptionalRatios() {
        when(optionService.getValue("ModelPrice")).thenReturn(Optional.of("{\"priced-model\":0.04}"));
        when(defaultModelRatioProvider.getDefaultModelRatioJson()).thenReturn("{}");
        when(optionService.getValue("billing_setting.billing_mode")).thenReturn(Optional.of("{}"));

        PricingRatioSnapshot snapshot = billingRatioService.resolvePricingRatio("priced-model");

        assertThat(snapshot.getQuotaType()).isEqualTo(1);
        assertThat(snapshot.getModelPrice()).isEqualByComparingTo("0.04");
        assertThat(snapshot.getModelRatio()).isZero();
        assertThat(snapshot.getCompletionRatio()).isZero();
        assertThat(snapshot.getCacheRatio()).isNull();
        assertThat(snapshot.getBillingMode()).isNull();
    }

    @Test
    void resolvePricingRatioUsesGoFallbackAndTieredExpression() {
        when(defaultModelRatioProvider.getDefaultModelRatioJson()).thenReturn("{}");
        when(optionService.getValue("billing_setting.billing_mode"))
                .thenReturn(Optional.of("{\"unknown-model\":\"tiered_expr\"}"));
        when(optionService.getValue("billing_setting.billing_expr"))
                .thenReturn(Optional.of("{\"unknown-model\":\"p + c\"}"));

        PricingRatioSnapshot snapshot = billingRatioService.resolvePricingRatio("unknown-model");

        assertThat(snapshot.getQuotaType()).isZero();
        assertThat(snapshot.getModelRatio()).isEqualByComparingTo("37.5");
        assertThat(snapshot.getCompletionRatio()).isEqualByComparingTo("1");
        assertThat(snapshot.getBillingMode()).isEqualTo("tiered_expr");
        assertThat(snapshot.getBillingExpr()).isEqualTo("p + c");
    }

    @Test
    void resolveUsesNormalizedModelForRuntimeRatios() {
        String matchingModel = "gemini-2.5-flash-thinking-*";
        when(optionService.getValue("ModelRatio"))
                .thenReturn(Optional.of("{\"" + matchingModel + "\":2}"));
        when(optionService.getValue("CompletionRatio"))
                .thenReturn(Optional.of("{\"" + matchingModel + "\":3}"));
        when(optionService.getValue("AudioRatio"))
                .thenReturn(Optional.of("{\"" + matchingModel + "\":4}"));
        when(optionService.getValue("AudioCompletionRatio"))
                .thenReturn(Optional.of("{\"" + matchingModel + "\":5}"));

        BillingRatioSnapshot snapshot = billingRatioService.resolve(
                "gemini-2.5-flash-thinking-2048", "default");

        assertThat(snapshot.getModelRatio()).isEqualByComparingTo("2");
        assertThat(snapshot.getCompletionRatio()).isEqualByComparingTo("3");
        assertThat(snapshot.getAudioRatio()).isEqualByComparingTo("4");
        assertThat(snapshot.getAudioCompletionRatio()).isEqualByComparingTo("5");
    }

    @Test
    void resolveGroupRatiosAppliesUserGroupOverride() {
        when(optionService.getValue("GroupRatio"))
                .thenReturn(Optional.of("{\"default\":1,\"vip\":0.8}"));
        when(optionService.getValue("group_ratio_setting.group_group_ratio"))
                .thenReturn(Optional.of("{\"member\":{\"vip\":0.6}}"));

        assertThat(billingRatioService.resolveGroupRatios("member"))
                .containsEntry("default", new java.math.BigDecimal("1"))
                .containsEntry("vip", new java.math.BigDecimal("0.6"));
    }
}
