package com.tingyao.ai.newapi.domain.billing.calculation;

/** 阶梯表达式编译后的不可变词法单元。 */
class TieredExpressionToken {

    enum Type {
        NUMBER, STRING, IDENTIFIER, SYMBOL, END
    }

    private final Type type;
    private final String text;

    TieredExpressionToken(Type type, String text) {
        this.type = type;
        this.text = text;
    }

    Type getType() {
        return type;
    }

    String getText() {
        return text;
    }
}
