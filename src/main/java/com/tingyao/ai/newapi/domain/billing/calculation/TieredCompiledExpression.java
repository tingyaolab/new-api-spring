package com.tingyao.ai.newapi.domain.billing.calculation;

import java.util.List;
import java.util.Set;

/** 缓存中的阶梯表达式编译结果。 */
class TieredCompiledExpression {

    private final List<TieredExpressionToken> tokens;
    private final Set<String> usedVariables;

    TieredCompiledExpression(List<TieredExpressionToken> tokens, Set<String> usedVariables) {
        this.tokens = tokens;
        this.usedVariables = usedVariables;
    }

    List<TieredExpressionToken> getTokens() {
        return tokens;
    }

    Set<String> getUsedVariables() {
        return usedVariables;
    }
}
