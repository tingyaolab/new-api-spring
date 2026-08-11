package com.tingyao.ai.newapi.domain.billing.calculation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.billing.model.TieredExpressionOutcome;
import com.tingyao.ai.newapi.domain.billing.model.TieredRequestInput;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Go v1 阶梯表达式的受限类型化运行时。 */
class TieredExpressionRuntime {

    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final TieredExpressionCompiler compiler = new TieredExpressionCompiler();

    TieredExpressionRuntime(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    TieredExpressionOutcome evaluate(String expression,
                                     Map<String, BigDecimal> variables,
                                     TieredRequestInput requestInput) {
        if (expression == null || expression.isBlank()) {
            throw invalid("Tiered expression is empty");
        }
        TieredCompiledExpression compiled = compiler.compile(expression);
        JsonNode requestBody = parseRequestBody(requestInput);
        Parser parser = new Parser(compiled.getTokens(), variables,
                requestInput == null ? TieredRequestInput.empty() : requestInput, requestBody, clock);
        TieredExpressionValue value = parser.parseExpression(true);
        parser.expectEnd();
        return new TieredExpressionOutcome(value.requireNumber(), parser.getMatchedTier());
    }

    Set<String> usedVariables(String expression) {
        if (expression == null || expression.isBlank()) {
            return Set.of();
        }
        return compiler.compile(expression).getUsedVariables();
    }

    int cacheSize() {
        return compiler.cacheSize();
    }

    void invalidateCache() {
        compiler.invalidateCache();
    }

    private JsonNode parseRequestBody(TieredRequestInput requestInput) {
        if (requestInput != null && requestInput.getBodyNode() != null) {
            return requestInput.getBodyNode();
        }
        if (requestInput != null && requestInput.getBodyText() != null) {
            try {
                return objectMapper.readTree(requestInput.getBodyText());
            } catch (IOException exception) {
                return objectMapper.createObjectNode();
            }
        }
        if (requestInput == null || requestInput.getBody().length == 0) {
            return null;
        }
        try {
            return objectMapper.readTree(requestInput.getBody());
        } catch (Exception exception) {
            return null;
        }
    }

    private static I18nBusinessException invalid(String ignoredDetail) {
        // 解析细节不直接暴露给用户，统一使用可国际化的参数错误响应。
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
    }

    /** 单次执行的递归下降解析器，未命中分支只消费语法。 */
    private static class Parser {

        private final List<TieredExpressionToken> tokens;
        private final Map<String, BigDecimal> variables;
        private final TieredRequestInput requestInput;
        private final JsonNode requestBody;
        private final Clock clock;
        private final TieredJsonPathResolver jsonPathResolver = new TieredJsonPathResolver();
        private int position;
        private String matchedTier;

        Parser(List<TieredExpressionToken> tokens,
               Map<String, BigDecimal> variables,
               TieredRequestInput requestInput,
               JsonNode requestBody,
               Clock clock) {
            this.tokens = tokens;
            this.variables = variables;
            this.requestInput = requestInput;
            this.requestBody = requestBody;
            this.clock = clock;
        }

        TieredExpressionValue parseExpression(boolean evaluate) {
            return parseTernary(evaluate);
        }

        void expectEnd() {
            if (current().getType() != TieredExpressionToken.Type.END) {
                throw invalid("Tiered expression is invalid");
            }
        }

        String getMatchedTier() {
            return matchedTier;
        }

        private TieredExpressionValue parseTernary(boolean evaluate) {
            TieredExpressionValue condition = parseLogicalOr(evaluate);
            if (!match("?")) {
                return condition;
            }
            boolean matched = evaluate && condition.requireBoolean();
            TieredExpressionValue trueValue = parseTernary(matched);
            require(":");
            TieredExpressionValue falseValue = parseTernary(evaluate && !matched);
            return !evaluate ? TieredExpressionValue.nullValue() : matched ? trueValue : falseValue;
        }

        private TieredExpressionValue parseLogicalOr(boolean evaluate) {
            TieredExpressionValue value = parseLogicalAnd(evaluate);
            while (match("||")) {
                boolean left = evaluate && value.requireBoolean();
                TieredExpressionValue right = parseLogicalAnd(evaluate && !left);
                value = evaluate ? TieredExpressionValue.bool(left || right.requireBoolean()) : TieredExpressionValue.nullValue();
            }
            return value;
        }

        private TieredExpressionValue parseLogicalAnd(boolean evaluate) {
            TieredExpressionValue value = parseEquality(evaluate);
            while (match("&&")) {
                boolean left = evaluate && value.requireBoolean();
                TieredExpressionValue right = parseEquality(evaluate && left);
                value = evaluate ? TieredExpressionValue.bool(left && right.requireBoolean()) : TieredExpressionValue.nullValue();
            }
            return value;
        }

        private TieredExpressionValue parseEquality(boolean evaluate) {
            TieredExpressionValue left = parseComparison(evaluate);
            while (true) {
                if (match("==")) {
                    TieredExpressionValue right = parseComparison(evaluate);
                    left = evaluate ? TieredExpressionValue.bool(left.equalTo(right)) : TieredExpressionValue.nullValue();
                } else if (match("!=")) {
                    TieredExpressionValue right = parseComparison(evaluate);
                    left = evaluate ? TieredExpressionValue.bool(!left.equalTo(right)) : TieredExpressionValue.nullValue();
                } else {
                    return left;
                }
            }
        }

        private TieredExpressionValue parseComparison(boolean evaluate) {
            TieredExpressionValue left = parseSum(evaluate);
            while (true) {
                String operator = matchAny("<=", ">=", "<", ">");
                if (operator == null) {
                    return left;
                }
                TieredExpressionValue right = parseSum(evaluate);
                left = evaluate ? TieredExpressionValue.bool(left.compare(right, operator)) : TieredExpressionValue.nullValue();
            }
        }

        private TieredExpressionValue parseSum(boolean evaluate) {
            TieredExpressionValue value = parseProduct(evaluate);
            while (true) {
                if (match("+")) {
                    TieredExpressionValue right = parseProduct(evaluate);
                    value = evaluate ? TieredExpressionValue.number(value.requireNumber().add(right.requireNumber())) : TieredExpressionValue.nullValue();
                } else if (match("-")) {
                    TieredExpressionValue right = parseProduct(evaluate);
                    value = evaluate ? TieredExpressionValue.number(value.requireNumber().subtract(right.requireNumber())) : TieredExpressionValue.nullValue();
                } else {
                    return value;
                }
            }
        }

        private TieredExpressionValue parseProduct(boolean evaluate) {
            TieredExpressionValue value = parseUnary(evaluate);
            while (true) {
                if (match("*")) {
                    TieredExpressionValue right = parseUnary(evaluate);
                    value = evaluate ? TieredExpressionValue.number(value.requireNumber().multiply(right.requireNumber())) : TieredExpressionValue.nullValue();
                } else if (match("/")) {
                    TieredExpressionValue right = parseUnary(evaluate);
                    value = evaluate ? TieredExpressionValue.number(value.requireNumber().divide(
                            right.requireNumber(), 8, RoundingMode.HALF_UP)) : TieredExpressionValue.nullValue();
                } else {
                    return value;
                }
            }
        }

        private TieredExpressionValue parseUnary(boolean evaluate) {
            if (match("!")) {
                TieredExpressionValue value = parseUnary(evaluate);
                return evaluate ? TieredExpressionValue.bool(!value.requireBoolean()) : TieredExpressionValue.nullValue();
            }
            if (match("-")) {
                TieredExpressionValue value = parseUnary(evaluate);
                return evaluate ? TieredExpressionValue.number(value.requireNumber().negate()) : TieredExpressionValue.nullValue();
            }
            if (match("+")) {
                return parseUnary(evaluate);
            }
            return parsePrimary(evaluate);
        }

        private TieredExpressionValue parsePrimary(boolean evaluate) {
            if (match("(")) {
                TieredExpressionValue value = parseExpression(evaluate);
                require(")");
                return value;
            }
            TieredExpressionToken token = current();
            if (token.getType() == TieredExpressionToken.Type.NUMBER) {
                position++;
                return evaluate ? TieredExpressionValue.number(parseNumber(token.getText())) : TieredExpressionValue.nullValue();
            }
            if (token.getType() == TieredExpressionToken.Type.STRING) {
                position++;
                return evaluate ? TieredExpressionValue.string(token.getText()) : TieredExpressionValue.nullValue();
            }
            if (token.getType() != TieredExpressionToken.Type.IDENTIFIER) {
                throw invalid("Tiered expression is invalid");
            }
            position++;
            String identifier = token.getText();
            if (current().getText().equals("(")) {
                return parseFunction(identifier, evaluate);
            }
            return switch (identifier) {
                case "true" -> evaluate ? TieredExpressionValue.bool(true) : TieredExpressionValue.nullValue();
                case "false" -> evaluate ? TieredExpressionValue.bool(false) : TieredExpressionValue.nullValue();
                case "nil" -> TieredExpressionValue.nullValue();
                default -> evaluate
                        ? TieredExpressionValue.number(variables.getOrDefault(identifier, BigDecimal.ZERO))
                        : TieredExpressionValue.nullValue();
            };
        }

        private TieredExpressionValue parseFunction(String name, boolean evaluate) {
            require("(");
            return switch (name) {
                case "tier" -> parseTier(evaluate);
                case "header" -> parseHeader(evaluate);
                case "param" -> parseParam(evaluate);
                case "has" -> parseHas(evaluate);
                case "max", "min" -> parseMinMax(name, evaluate);
                case "abs", "ceil", "floor" -> parseMath(name, evaluate);
                case "hour", "minute", "weekday", "month", "day" -> parseTime(name, evaluate);
                default -> throw invalid("Unsupported tiered expression function: " + name);
            };
        }

        private TieredExpressionValue parseTier(boolean evaluate) {
            TieredExpressionValue name = parseExpression(evaluate);
            require(",");
            TieredExpressionValue value = parseExpression(evaluate);
            require(")");
            if (evaluate) {
                matchedTier = name.requireString();
                return TieredExpressionValue.number(value.requireNumber());
            }
            return TieredExpressionValue.nullValue();
        }

        private TieredExpressionValue parseHeader(boolean evaluate) {
            TieredExpressionValue key = parseExpression(evaluate);
            require(")");
            return evaluate ? TieredExpressionValue.string(requestInput.getHeader(key.requireString())) : TieredExpressionValue.nullValue();
        }

        private TieredExpressionValue parseParam(boolean evaluate) {
            TieredExpressionValue path = parseExpression(evaluate);
            require(")");
            return evaluate ? readParam(path.requireString()) : TieredExpressionValue.nullValue();
        }

        private TieredExpressionValue parseHas(boolean evaluate) {
            TieredExpressionValue source = parseExpression(evaluate);
            require(",");
            TieredExpressionValue substring = parseExpression(evaluate);
            require(")");
            if (!evaluate || source.isNull() || substring.requireString().isEmpty()) {
                return evaluate ? TieredExpressionValue.bool(false) : TieredExpressionValue.nullValue();
            }
            return TieredExpressionValue.bool(source.asDisplayString().contains(substring.requireString()));
        }

        private TieredExpressionValue parseMinMax(String name, boolean evaluate) {
            TieredExpressionValue first = parseExpression(evaluate);
            require(",");
            TieredExpressionValue second = parseExpression(evaluate);
            require(")");
            if (!evaluate) {
                return TieredExpressionValue.nullValue();
            }
            BigDecimal left = first.requireNumber();
            BigDecimal right = second.requireNumber();
            return TieredExpressionValue.number("max".equals(name) ? left.max(right) : left.min(right));
        }

        private TieredExpressionValue parseMath(String name, boolean evaluate) {
            TieredExpressionValue argument = parseExpression(evaluate);
            require(")");
            if (!evaluate) {
                return TieredExpressionValue.nullValue();
            }
            BigDecimal value = argument.requireNumber();
            return switch (name) {
                case "abs" -> TieredExpressionValue.number(value.abs());
                case "ceil" -> TieredExpressionValue.number(value.setScale(0, RoundingMode.CEILING));
                default -> TieredExpressionValue.number(value.setScale(0, RoundingMode.FLOOR));
            };
        }

        private TieredExpressionValue parseTime(String name, boolean evaluate) {
            TieredExpressionValue argument = parseExpression(evaluate);
            require(")");
            if (!evaluate) {
                return TieredExpressionValue.nullValue();
            }
            ZonedDateTime time = ZonedDateTime.now(clock).withZoneSameInstant(resolveZone(argument.requireString()));
            return switch (name) {
                case "hour" -> TieredExpressionValue.number(time.getHour());
                case "minute" -> TieredExpressionValue.number(time.getMinute());
                case "weekday" -> TieredExpressionValue.number(time.getDayOfWeek().getValue() % 7);
                case "month" -> TieredExpressionValue.number(time.getMonthValue());
                default -> TieredExpressionValue.number(time.getDayOfMonth());
            };
        }

        private TieredExpressionValue readParam(String path) {
            if (requestBody == null || path == null || path.trim().isEmpty()) {
                return TieredExpressionValue.nullValue();
            }
            JsonNode node = jsonPathResolver.resolve(requestBody, path.trim());
            if (node.isMissingNode() || node.isNull()) {
                return TieredExpressionValue.nullValue();
            }
            if (node.isNumber()) {
                return TieredExpressionValue.number(node.decimalValue());
            }
            if (node.isBoolean()) {
                return TieredExpressionValue.bool(node.booleanValue());
            }
            if (node.isTextual()) {
                return TieredExpressionValue.string(node.textValue());
            }
            return TieredExpressionValue.object(node);
        }

        private ZoneId resolveZone(String zone) {
            if (zone == null || zone.trim().isEmpty()) {
                return ZoneOffset.UTC;
            }
            try {
                return ZoneId.of(zone.trim());
            } catch (RuntimeException exception) {
                return ZoneOffset.UTC;
            }
        }

        private BigDecimal parseNumber(String value) {
            try {
                return new BigDecimal(value);
            } catch (NumberFormatException exception) {
                throw invalid("Tiered expression number is invalid");
            }
        }

        private TieredExpressionToken current() {
            return tokens.get(position);
        }

        private boolean match(String symbol) {
            if (!current().getText().equals(symbol)) {
                return false;
            }
            position++;
            return true;
        }

        private String matchAny(String... symbols) {
            for (String symbol : symbols) {
                if (match(symbol)) {
                    return symbol;
                }
            }
            return null;
        }

        private void require(String symbol) {
            if (!match(symbol)) {
                throw invalid("Tiered expression is invalid");
            }
        }
    }

}
