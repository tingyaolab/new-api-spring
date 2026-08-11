package com.tingyao.ai.newapi.domain.billing.calculation;

import com.tingyao.ai.newapi.domain.billing.model.TieredTokenUsage;
import com.tingyao.ai.newapi.domain.billing.model.TieredExpressionOutcome;
import com.tingyao.ai.newapi.domain.billing.model.TieredRequestInput;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TieredExpressionEvaluatorTest {

    private final TieredExpressionEvaluator evaluator = new TieredExpressionEvaluator();

    @Test
    void evaluateSupportsArithmeticTernaryAndTierFunction() {
        Map<String, BigDecimal> variables = new LinkedHashMap<>();
        variables.put("p", BigDecimal.valueOf(1000));
        variables.put("c", BigDecimal.valueOf(200));

        BigDecimal value = evaluator.evaluate("p > 500 ? tier(\"input\", p * 2) + c * 4 : 0", variables);

        assertThat(value).isEqualByComparingTo("2800");
    }

    @Test
    void calculateQuotaConvertsDollarsPerMillionTokensToQuota() {
        Map<String, BigDecimal> variables = new LinkedHashMap<>();
        variables.put("p", BigDecimal.valueOf(1000));
        variables.put("c", BigDecimal.valueOf(200));

        int quota = evaluator.calculateQuota("p * 2 + c * 4", variables, BigDecimal.ONE, BigDecimal.valueOf(500000));

        assertThat(quota).isEqualTo(1400);
    }

    @Test
    void evaluateSupportsShanghaiTimeWindowExpressionFromBillingSetting() {
        TieredExpressionEvaluator fixedClockEvaluator = new TieredExpressionEvaluator(
                Clock.fixed(Instant.parse("2026-07-22T02:00:00Z"), ZoneOffset.UTC));
        Map<String, BigDecimal> variables = new LinkedHashMap<>();
        variables.put("p", BigDecimal.valueOf(1_000_000));
        variables.put("c", BigDecimal.valueOf(500_000));
        variables.put("cr", BigDecimal.valueOf(100_000));

        BigDecimal value = fixedClockEvaluator.evaluate(
                "(tier(\"base\", p * 1 + c * 2 + cr * 0.02))"
                        + " * (hour(\"Asia/Shanghai\") >= 9 && hour(\"Asia/Shanghai\") < 12 ? 2 : 1)"
                        + " * (hour(\"Asia/Shanghai\") >= 14 && hour(\"Asia/Shanghai\") < 18 ? 2 : 1)",
                variables);

        assertThat(value).isEqualByComparingTo("4004000");
    }

    @Test
    void evaluateSupportsLogicalShortCircuitAndMathFunctions() {
        Map<String, BigDecimal> variables = new LinkedHashMap<>();
        variables.put("p", BigDecimal.ONE);

        BigDecimal value = evaluator.evaluate(
                "0 && p / 0 > 0 ? 999 : abs(-2.5) + ceil(1.2) + floor(1.8)", variables);

        assertThat(value).isEqualByComparingTo("5.5");
    }

    @Test
    void buildTokenVariablesUsesExactIdentifiersInsteadOfSubstrings() {
        TieredTokenUsage usage = new TieredTokenUsage(
                100, 50, 20, 10, 7, 3, 4, 6, 5, 7, false);

        Map<String, BigDecimal> variables = evaluator.buildTokenVariables(
                "tier(\"cr\", p) + cc1h + img_o", usage);

        assertThat(variables.get("p")).isEqualByComparingTo("100");
        assertThat(variables.get("c")).isEqualByComparingTo("44");
        assertThat(variables.get("cc")).isEqualByComparingTo("10");
        assertThat(variables.get("cc1h")).isEqualByComparingTo("0");
        assertThat(evaluator.findUsedVariables("tier(\"cr\", p) + cc1h + img_o"))
                .contains("p", "cc1h", "img_o")
                .doesNotContain("cr", "cc", "img");
    }

    @Test
    void buildTokenVariablesSeparatesExplicitMultimodalDetails() {
        TieredTokenUsage usage = new TieredTokenUsage(
                100, 50, 20, 10, 0, 0, 4, 6, 5, 7, false);

        Map<String, BigDecimal> variables = evaluator.buildTokenVariables(
                "p + c + cr + cc + img + img_o + ai + ao", usage);

        assertThat(variables.get("p")).isEqualByComparingTo("61");
        assertThat(variables.get("c")).isEqualByComparingTo("37");
    }

    @Test
    void buildTokenVariablesUsesAnthropicCacheBucketsWithoutDoubleCounting() {
        TieredTokenUsage usage = new TieredTokenUsage(
                100, 50, 20, 10, 7, 3, 0, 0, 0, 0, true);

        Map<String, BigDecimal> variables = evaluator.buildTokenVariables(
                "p + cr + cc + cc1h", usage);

        assertThat(variables.get("p")).isEqualByComparingTo("100");
        assertThat(variables.get("cc")).isEqualByComparingTo("7");
        assertThat(variables.get("cc1h")).isEqualByComparingTo("3");
        assertThat(variables.get("len")).isEqualByComparingTo("130");
    }

    @Test
    void evaluateWithRequestSupportsStringBooleanArrayAndMissingProbes() {
        Map<String, BigDecimal> variables = new LinkedHashMap<>();
        variables.put("p", BigDecimal.valueOf(100));
        variables.put("c", BigDecimal.valueOf(10));
        TieredRequestInput requestInput = new TieredRequestInput(
                Map.of("Anthropic-Beta", " fast-mode-2026-02-01 "),
                """
                        {"service_tier":"fast","stream_options":{"fast_mode":true},
                        "messages":[{},{},{}]}
                        """.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        TieredExpressionOutcome outcome = evaluator.evaluateWithRequest(
                "param(\"service_tier\") == \"fast\""
                        + " && param(\"stream_options.fast_mode\") == true"
                        + " && param(\"messages.#\") > 2"
                        + " && param(\"missing.value\") == nil"
                        + " && has(header(\"anthropic-beta\"), \"fast-mode\")"
                        + " ? tier(\"fast\", p * 4 + c * 20) : tier(\"normal\", p)",
                variables,
                requestInput);

        assertThat(outcome.getValue()).isEqualByComparingTo("600");
        assertThat(outcome.getMatchedTier()).isEqualTo("fast");
    }

    @Test
    void typedRuntimeCachesCompiledExpressionsAndCanInvalidateCache() {
        TieredExpressionRuntime runtime = new TieredExpressionRuntime(
                new com.fasterxml.jackson.databind.ObjectMapper(), Clock.systemUTC());

        runtime.evaluate("p + 1", Map.of("p", BigDecimal.ONE), TieredRequestInput.empty());
        runtime.evaluate("p + 1", Map.of("p", BigDecimal.TEN), TieredRequestInput.empty());

        assertThat(runtime.cacheSize()).isEqualTo(1);
        runtime.invalidateCache();
        assertThat(runtime.cacheSize()).isZero();
    }

    @Test
    void evaluateWithRequestSupportsGjsonQueryPath() {
        TieredRequestInput requestInput = new TieredRequestInput(Map.of(), """
                {"items":[{"type":"fast","price":2},{"type":"slow","price":5}]}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        TieredExpressionOutcome outcome = evaluator.evaluateWithRequest(
                "param(\"items.#(type==\\\"fast\\\").price\") == 2"
                        + " ? tier(\"fast\", p * 2) : tier(\"normal\", p)",
                Map.of("p", BigDecimal.TEN), requestInput);

        assertThat(outcome.getValue()).isEqualByComparingTo("20");
        assertThat(outcome.getMatchedTier()).isEqualTo("fast");
    }

    @Test
    void evaluateWithRequestSupportsGjsonPipeAndStructuralModifier() {
        TieredRequestInput requestInput = new TieredRequestInput(Map.of(), """
                {"items":[{"price":2},{"price":7}],"nested":[1,[2,[3]]]}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        TieredExpressionOutcome outcome = evaluator.evaluateWithRequest(
                "param(\"items.@reverse|0.price\") == 7"
                        + " && param(\"nested.@flatten:{\\\"deep\\\":true}|#\") == 3"
                        + " ? tier(\"modified\", p * 2) : tier(\"normal\", p)",
                Map.of("p", BigDecimal.TEN), requestInput);

        assertThat(outcome.getValue()).isEqualByComparingTo("20");
        assertThat(outcome.getMatchedTier()).isEqualTo("modified");
    }

    @Test
    void evaluateWithRequestSupportsGjsonMultipathLiteralAndHashProjection() {
        TieredRequestInput requestInput = new TieredRequestInput(Map.of(), """
                {"items":[{"price":2},{"price":7}]}
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        TieredExpressionOutcome outcome = evaluator.evaluateWithRequest(
                "param(\"{\\\"selected\\\":items.#.price}|selected.1\") == 7"
                        + " && param(\"!true\") == true"
                        + " ? tier(\"document\", p * 2) : tier(\"normal\", p)",
                Map.of("p", BigDecimal.TEN), requestInput);

        assertThat(outcome.getValue()).isEqualByComparingTo("20");
        assertThat(outcome.getMatchedTier()).isEqualTo("document");
    }
}
