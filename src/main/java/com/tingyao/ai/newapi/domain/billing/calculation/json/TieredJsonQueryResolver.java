package com.tingyao.ai.newapi.domain.billing.calculation.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** 执行 GJSON 数组查询与比较转换。 */
public class TieredJsonQueryResolver {

    /** 操作符按最长优先匹配。 */
    private static final List<String> QUERY_OPERATORS =
            List.of("!%", "==", "!=", ">=", "<=", "%", "=", ">", "<");

    /** 单井号返回首项，双井号收集全部。 */
    public List<JsonNode> resolve(JsonNode sourceNode,
                                  String segment,
                                  BiFunction<JsonNode, String, JsonNode> pathResolver) {
        if (!sourceNode.isArray()) {
            return List.of();
        }
        int closingParenthesis = findClosingParenthesis(segment);
        if (closingParenthesis < 0) {
            return List.of();
        }
        String condition = segment.substring(2, closingParenthesis);
        boolean collectAll = closingParenthesis + 1 < segment.length()
                && segment.charAt(closingParenthesis + 1) == '#';
        List<JsonNode> matches = new ArrayList<>();
        for (JsonNode item : sourceNode) {
            if (!matchesCondition(item, condition, pathResolver)) {
                continue;
            }
            matches.add(item);
            if (!collectAll) {
                break;
            }
        }
        return matches;
    }

    /** 查询尾部井号决定结果数组语义。 */
    public boolean collectsAllMatches(String segment) {
        int closingParenthesis = findClosingParenthesis(segment);
        return closingParenthesis >= 0 && closingParenthesis + 1 < segment.length()
                && segment.charAt(closingParenthesis + 1) == '#';
    }

    /** 比较路径允许为空以代表当前元素。 */
    private boolean matchesCondition(JsonNode item,
                                     String condition,
                                     BiFunction<JsonNode, String, JsonNode> pathResolver) {
        QueryOperation operation = parseOperation(condition);
        if (operation == null) {
            JsonNode value = pathResolver.apply(item, condition.trim());
            return !value.isMissingNode() && !value.isNull();
        }
        JsonNode actualNode = operation.path.isBlank()
                ? item
                : pathResolver.apply(item, operation.path);
        // tilde 先转换实际值，再与 true 比较。
        if (operation.expected.startsWith("~")) {
            Boolean tildeValue = convertTildeValue(actualNode, operation.expected);
            return tildeValue != null
                    && compare(JsonNodeFactory.instance.booleanNode(tildeValue), Boolean.TRUE, operation.operator);
        }
        if (actualNode.isMissingNode()) {
            return false;
        }
        Object expected = parseLiteral(operation.expected);
        return compare(actualNode, expected, operation.operator);
    }

    /** 对齐 GJSON 的真假、null 与存在性转换。 */
    private Boolean convertTildeValue(JsonNode actualNode, String expected) {
        return switch (expected.substring(1)) {
            case "*" -> !actualNode.isMissingNode();
            case "null" -> actualNode.isMissingNode() || actualNode.isNull();
            case "true" -> isTrueish(actualNode);
            case "false" -> isFalseish(actualNode);
            default -> null;
        };
    }

    /** trueish 只接受 GJSON 支持的标量。 */
    private boolean isTrueish(JsonNode value) {
        if (value.isBoolean()) {
            return value.booleanValue();
        }
        if (value.isNumber()) {
            return value.decimalValue().compareTo(BigDecimal.ZERO) != 0;
        }
        if (!value.isTextual()) {
            return false;
        }
        String text = value.textValue();
        return "1".equals(text) || "t".equalsIgnoreCase(text) || "true".equalsIgnoreCase(text);
    }

    /** null 与缺失值都属于 falseish。 */
    private boolean isFalseish(JsonNode value) {
        if (value.isMissingNode() || value.isNull()) {
            return true;
        }
        if (value.isBoolean()) {
            return !value.booleanValue();
        }
        if (value.isNumber()) {
            return value.decimalValue().compareTo(BigDecimal.ZERO) == 0;
        }
        if (!value.isTextual()) {
            return false;
        }
        String text = value.textValue();
        return "0".equals(text) || "f".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text);
    }

    /** 扫描时忽略引号与嵌套查询。 */
    private QueryOperation parseOperation(String condition) {
        boolean quoted = false;
        boolean escaped = false;
        int parenthesisDepth = 0;
        for (int index = 0; index < condition.length(); index++) {
            char character = condition.charAt(index);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (character == '\\') {
                escaped = true;
                continue;
            }
            if (character == '"') {
                quoted = !quoted;
                continue;
            }
            if (quoted) {
                continue;
            }
            if (character == '(') {
                parenthesisDepth++;
                continue;
            }
            if (character == ')') {
                parenthesisDepth--;
                continue;
            }
            if (parenthesisDepth > 0) {
                continue;
            }
            // 嵌套查询中的操作符不属于外层。
            for (String operator : QUERY_OPERATORS) {
                if (condition.startsWith(operator, index)) {
                    return new QueryOperation(
                            condition.substring(0, index).trim(),
                            operator,
                            condition.substring(index + operator.length()).trim());
                }
            }
        }
        return null;
    }

    /** 模式操作符和顺序操作符分别处理。 */
    private boolean compare(JsonNode actualNode, Object expected, String operator) {
        if ("%".equals(operator) || "!%".equals(operator)) {
            boolean matched = globMatches(String.valueOf(expected), actualNode.asText());
            return "%".equals(operator) ? matched : !matched;
        }
        int compared = compareValues(actualNode, expected);
        return switch (operator) {
            case "=", "==" -> compared == 0;
            case "!=" -> compared != 0;
            case ">" -> compared > 0;
            case ">=" -> compared >= 0;
            case "<" -> compared < 0;
            case "<=" -> compared <= 0;
            default -> false;
        };
    }

    /** 同类型值按原生数值或布尔语义比较。 */
    private int compareValues(JsonNode actualNode, Object expected) {
        if (actualNode.isNumber() && expected instanceof BigDecimal expectedNumber) {
            return actualNode.decimalValue().compareTo(expectedNumber);
        }
        if (actualNode.isBoolean() && expected instanceof Boolean expectedBoolean) {
            return Boolean.compare(actualNode.booleanValue(), expectedBoolean);
        }
        if (actualNode.isNull() && expected == null) {
            return 0;
        }
        return actualNode.asText().compareTo(expected == null ? "null" : String.valueOf(expected));
    }

    /** 查询常量支持字符串、布尔、null 和数字。 */
    private Object parseLiteral(String source) {
        if (source.length() >= 2 && source.startsWith("\"") && source.endsWith("\"")) {
            return unescape(source.substring(1, source.length() - 1));
        }
        if ("true".equals(source) || "false".equals(source)) {
            return Boolean.valueOf(source);
        }
        if ("null".equals(source) || "nil".equals(source)) {
            return null;
        }
        try {
            return new BigDecimal(source);
        } catch (NumberFormatException exception) {
            return source;
        }
    }

    /** 定位查询外层右括号。 */
    private int findClosingParenthesis(String segment) {
        boolean quoted = false;
        boolean escaped = false;
        int depth = 1;
        for (int index = 2; index < segment.length(); index++) {
            char character = segment.charAt(index);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (character == '\\') {
                escaped = true;
                continue;
            }
            if (character == '"') {
                quoted = !quoted;
            } else if (!quoted && character == '(') {
                depth++;
            } else if (!quoted && character == ')' && --depth == 0) {
                return index;
            }
        }
        return -1;
    }

    /** 使用动态规划对齐 GJSON 的星号和问号匹配。 */
    private boolean globMatches(String pattern, String value) {
        int patternLength = pattern.length();
        int valueLength = value.length();
        boolean[][] matches = new boolean[patternLength + 1][valueLength + 1];
        matches[0][0] = true;
        for (int patternIndex = 1; patternIndex <= patternLength; patternIndex++) {
            char patternCharacter = pattern.charAt(patternIndex - 1);
            if (patternCharacter == '*') {
                matches[patternIndex][0] = matches[patternIndex - 1][0];
            }
            for (int valueIndex = 1; valueIndex <= valueLength; valueIndex++) {
                if (patternCharacter == '*') {
                    matches[patternIndex][valueIndex] = matches[patternIndex - 1][valueIndex]
                            || matches[patternIndex][valueIndex - 1];
                } else if (patternCharacter == '?' || patternCharacter == value.charAt(valueIndex - 1)) {
                    matches[patternIndex][valueIndex] = matches[patternIndex - 1][valueIndex - 1];
                }
            }
        }
        return matches[patternLength][valueLength];
    }

    private String unescape(String value) {
        return value.replace("\\\"", "\"").replace("\\\\", "\\");
    }

    /** 保存一次查询比较的三部分。 */
    private static class QueryOperation {
        private final String path;
        private final String operator;
        private final String expected;

        QueryOperation(String path, String operator, String expected) {
            this.path = path;
            this.operator = operator;
            this.expected = expected;
        }
    }
}
