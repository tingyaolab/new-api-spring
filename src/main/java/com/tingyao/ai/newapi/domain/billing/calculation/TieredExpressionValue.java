package com.tingyao.ai.newapi.domain.billing.calculation;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;

import java.math.BigDecimal;

/** 阶梯表达式的受限运行值，禁止字符串隐式参与算术。 */
class TieredExpressionValue {

    private final Object value;

    private TieredExpressionValue(Object value) {
        this.value = value;
    }

    static TieredExpressionValue number(long value) {
        return number(BigDecimal.valueOf(value));
    }

    static TieredExpressionValue number(BigDecimal value) {
        return new TieredExpressionValue(value);
    }

    static TieredExpressionValue string(String value) {
        return new TieredExpressionValue(value == null ? "" : value);
    }

    static TieredExpressionValue bool(boolean value) {
        return new TieredExpressionValue(value);
    }

    static TieredExpressionValue object(JsonNode value) {
        return new TieredExpressionValue(value);
    }

    static TieredExpressionValue nullValue() {
        return new TieredExpressionValue(null);
    }

    boolean isNull() {
        return value == null;
    }

    BigDecimal requireNumber() {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        throw invalid();
    }

    String requireString() {
        if (value instanceof String string) {
            return string;
        }
        throw invalid();
    }

    boolean requireBoolean() {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.signum() != 0;
        }
        throw invalid();
    }

    boolean equalTo(TieredExpressionValue other) {
        if (value == null || other.value == null) {
            return value == other.value;
        }
        if (value instanceof BigDecimal left && other.value instanceof BigDecimal right) {
            return left.compareTo(right) == 0;
        }
        return value.equals(other.value);
    }

    boolean compare(TieredExpressionValue other, String operator) {
        int compared;
        if (value instanceof BigDecimal left && other.value instanceof BigDecimal right) {
            compared = left.compareTo(right);
        } else if (value instanceof String left && other.value instanceof String right) {
            compared = left.compareTo(right);
        } else {
            throw invalid();
        }
        return switch (operator) {
            case "<" -> compared < 0;
            case "<=" -> compared <= 0;
            case ">" -> compared > 0;
            default -> compared >= 0;
        };
    }

    String asDisplayString() {
        if (value == null) {
            return "<nil>";
        }
        return value instanceof JsonNode jsonNode ? jsonNode.toString() : String.valueOf(value);
    }

    private I18nBusinessException invalid() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
    }
}
