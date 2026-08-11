package com.tingyao.ai.newapi.domain.billing.calculation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.model.QuotaCalculationResult;
import com.tingyao.ai.newapi.domain.billing.model.TieredExpressionOutcome;
import com.tingyao.ai.newapi.domain.billing.model.TieredRequestInput;
import com.tingyao.ai.newapi.domain.billing.model.TieredTokenUsage;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** 阶梯表达式求值及 token 参数归一化入口。 */
@Component
public class TieredExpressionEvaluator {

    private final TieredExpressionRuntime runtime;

    public TieredExpressionEvaluator() {
        this(Clock.systemUTC());
    }

    TieredExpressionEvaluator(Clock clock) {
        this.runtime = new TieredExpressionRuntime(new ObjectMapper(), clock);
    }

    public int calculateQuota(String expression,
                              Map<String, BigDecimal> variables,
                              BigDecimal groupRatio,
                              BigDecimal quotaPerUnit) {
        return new BillingQuotaCalculator().quotaFromDecimal(calculateQuotaValue(
                expression, variables, groupRatio, quotaPerUnit, TieredRequestInput.empty()).getValue());
    }

    public QuotaCalculationResult calculateQuotaChecked(String expression,
                                                         Map<String, BigDecimal> variables,
                                                         BigDecimal groupRatio,
                                                         BigDecimal quotaPerUnit) {
        return new BillingQuotaCalculator().quotaFromDecimalChecked(calculateQuotaValue(
                expression, variables, groupRatio, quotaPerUnit, TieredRequestInput.empty()).getValue());
    }

    /** 使用冻结请求上下文计算最终 quota 数值和命中档位。 */
    public TieredExpressionOutcome calculateQuotaValue(String expression,
                                                       Map<String, BigDecimal> variables,
                                                       BigDecimal groupRatio,
                                                       BigDecimal quotaPerUnit,
                                                       TieredRequestInput requestInput) {
        TieredExpressionOutcome expressionOutcome = runtime.evaluate(expression, variables, requestInput);
        BigDecimal quotaValue = expressionOutcome.getValue()
                .multiply(quotaPerUnit)
                .divide(BigDecimal.valueOf(1_000_000), 8, RoundingMode.HALF_UP)
                .multiply(groupRatio);
        return new TieredExpressionOutcome(quotaValue, expressionOutcome.getMatchedTier());
    }

    /** 按 Go 的已使用变量规则生成阶梯计费参数。 */
    public Map<String, BigDecimal> buildTokenVariables(String expression, TieredTokenUsage usage) {
        Set<String> usedVariables = findUsedVariables(expression);
        boolean anthropic = usage.isAnthropicSemantic();
        long cacheCreationTokens = anthropic
                ? usage.getCacheCreation5mTokens()
                : usage.getCacheCreationTokens();
        long cacheCreation1hTokens = anthropic ? usage.getCacheCreation1hTokens() : 0;
        long promptTokens = usage.getPromptTokens();
        long completionTokens = usage.getCompletionTokens();
        long length = anthropic
                ? promptTokens + usage.getCachedTokens() + cacheCreationTokens + cacheCreation1hTokens
                : promptTokens;

        // GPT 格式总量包含细分类别，仅在表达式显式定价时从基础 token 中扣除。
        if (!anthropic) {
            promptTokens = subtractWhenUsed(promptTokens, usage.getCachedTokens(), "cr", usedVariables);
            promptTokens = subtractWhenUsed(promptTokens, cacheCreationTokens, "cc", usedVariables);
            promptTokens = subtractWhenUsed(promptTokens, cacheCreation1hTokens, "cc1h", usedVariables);
            promptTokens = subtractWhenUsed(promptTokens, usage.getInputImageTokens(), "img", usedVariables);
            promptTokens = subtractWhenUsed(promptTokens, usage.getInputAudioTokens(), "ai", usedVariables);
            completionTokens = subtractWhenUsed(
                    completionTokens, usage.getOutputImageTokens(), "img_o", usedVariables);
            completionTokens = subtractWhenUsed(
                    completionTokens, usage.getOutputAudioTokens(), "ao", usedVariables);
        }

        Map<String, BigDecimal> variables = new LinkedHashMap<>();
        variables.put("p", decimal(promptTokens));
        variables.put("c", decimal(completionTokens));
        variables.put("len", decimal(length));
        variables.put("cr", decimal(usage.getCachedTokens()));
        variables.put("cc", decimal(cacheCreationTokens));
        variables.put("cc1h", decimal(cacheCreation1hTokens));
        variables.put("img", decimal(usage.getInputImageTokens()));
        variables.put("img_o", decimal(usage.getOutputImageTokens()));
        variables.put("ai", decimal(usage.getInputAudioTokens()));
        variables.put("ao", decimal(usage.getOutputAudioTokens()));
        return variables;
    }

    BigDecimal evaluate(String expression, Map<String, BigDecimal> variables) {
        return evaluateWithRequest(expression, variables, TieredRequestInput.empty()).getValue();
    }

    TieredExpressionOutcome evaluateWithRequest(String expression,
                                                Map<String, BigDecimal> variables,
                                                TieredRequestInput requestInput) {
        return runtime.evaluate(expression, variables, requestInput);
    }

    Set<String> findUsedVariables(String expression) {
        return runtime.usedVariables(expression);
    }

    private long subtractWhenUsed(long total, long detail, String variable, Set<String> usedVariables) {
        return usedVariables.contains(variable) ? total - detail : total;
    }

    private BigDecimal decimal(long value) {
        return BigDecimal.valueOf(Math.max(value, 0));
    }
}
