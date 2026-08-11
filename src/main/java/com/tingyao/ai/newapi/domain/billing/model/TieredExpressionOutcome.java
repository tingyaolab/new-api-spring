package com.tingyao.ai.newapi.domain.billing.model;

import java.math.BigDecimal;

/** 阶梯表达式的数值结果及命中档位。 */
public class TieredExpressionOutcome {

    private final BigDecimal value;
    private final String matchedTier;

    public TieredExpressionOutcome(BigDecimal value, String matchedTier) {
        this.value = value;
        this.matchedTier = matchedTier;
    }

    public BigDecimal getValue() {
        return value;
    }

    public String getMatchedTier() {
        return matchedTier;
    }
}
