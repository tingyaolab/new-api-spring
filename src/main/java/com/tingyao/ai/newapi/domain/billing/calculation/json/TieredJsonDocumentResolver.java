package com.tingyao.ai.newapi.domain.billing.calculation.json;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

/** 构造 GJSON multipath 文档并解析静态 literal。 */
public class TieredJsonDocumentResolver {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /** 仅接管顶层文档构造语法。 */
    public boolean supports(String path) {
        return path != null && !path.isEmpty()
                && (path.charAt(0) == '{' || path.charAt(0) == '[' || path.charAt(0) == '!');
    }

    /** 构造完成后继续处理点路径或 pipe。 */
    public JsonNode resolve(JsonNode sourceNode,
                            String path,
                            BiFunction<JsonNode, String, JsonNode> pathResolver) {
        if (!supports(path)) {
            return MissingNode.getInstance();
        }
        ParsedDocument document = path.charAt(0) == '!'
                ? parseLiteral(path)
                : resolveMultipath(sourceNode, path, pathResolver);
        if (document == null || document.value.isMissingNode()) {
            return MissingNode.getInstance();
        }
        return resolveSuffix(document.value, path.substring(document.endIndex), pathResolver);
    }

    /** 外层括号决定新文档类型。 */
    private ParsedDocument resolveMultipath(JsonNode sourceNode,
                                             String path,
                                             BiFunction<JsonNode, String, JsonNode> pathResolver) {
        int closingIndex = findStructureEnd(path, 0);
        if (closingIndex < 0) {
            return null;
        }
        List<SubSelector> selectors = parseSelectors(path.substring(1, closingIndex));
        JsonNode result = path.charAt(0) == '{'
                ? buildObject(sourceNode, selectors, pathResolver)
                : buildArray(sourceNode, selectors, pathResolver);
        return new ParsedDocument(result, closingIndex + 1);
    }

    /** 缺失选择器不会写入结果对象。 */
    private ObjectNode buildObject(JsonNode sourceNode,
                                   List<SubSelector> selectors,
                                   BiFunction<JsonNode, String, JsonNode> pathResolver) {
        ObjectNode result = JsonNodeFactory.instance.objectNode();
        for (SubSelector selector : selectors) {
            JsonNode value = pathResolver.apply(sourceNode, selector.path);
            if (value.isMissingNode()) {
                continue;
            }
            result.set(resolveFieldName(selector), value);
        }
        return result;
    }

    /** 缺失选择器不会占用数组位置。 */
    private ArrayNode buildArray(JsonNode sourceNode,
                                 List<SubSelector> selectors,
                                 BiFunction<JsonNode, String, JsonNode> pathResolver) {
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        for (SubSelector selector : selectors) {
            JsonNode value = pathResolver.apply(sourceNode, selector.path);
            if (!value.isMissingNode()) {
                result.add(value);
            }
        }
        return result;
    }

    /** 显式别名优先于路径末段名称。 */
    private String resolveFieldName(SubSelector selector) {
        if (!selector.name.isEmpty()) {
            if (selector.name.startsWith("\"") && selector.name.endsWith("\"")) {
                try {
                    return OBJECT_MAPPER.readValue(selector.name, String.class);
                } catch (JsonProcessingException ignored) {
                    // 非法 JSON 名称按 GJSON 普通名称处理。
                }
            }
            return selector.name;
        }
        String lastComponent = nameOfLast(selector.path);
        return isSimpleName(lastComponent) ? lastComponent : "_";
    }

    /** 逗号和冒号仅在选择器顶层生效。 */
    private List<SubSelector> parseSelectors(String content) {
        List<SubSelector> selectors = new ArrayList<>();
        int start = 0;
        int colon = -1;
        int depth = 0;
        int modifier = -1;
        boolean quoted = false;
        boolean escaped = false;
        for (int index = 0; index <= content.length(); index++) {
            char character = index < content.length() ? content.charAt(index) : ',';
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
            if (character == '@' && modifier < 0 && index > 0
                    && (content.charAt(index - 1) == '.' || content.charAt(index - 1) == '|')) {
                modifier = index;
            } else if (character == ':' && depth == 0 && colon < 0 && modifier < 0) {
                colon = index;
            } else if (character == '[' || character == '{' || character == '(') {
                depth++;
            } else if (character == ']' || character == '}' || character == ')') {
                depth--;
            } else if (character == ',' && depth == 0) {
                addSelector(content, start, index, colon, selectors);
                start = index + 1;
                colon = -1;
                modifier = -1;
            }
        }
        return selectors;
    }

    /** 空选择器不参与文档构造。 */
    private void addSelector(String content,
                             int start,
                             int end,
                             int colon,
                             List<SubSelector> selectors) {
        String name = colon < 0 ? "" : content.substring(start, colon).trim();
        String path = content.substring(colon < 0 ? start : colon + 1, end).trim();
        if (!path.isEmpty()) {
            selectors.add(new SubSelector(name, path));
        }
    }

    /** literal 可携带后续路径。 */
    private ParsedDocument parseLiteral(String path) {
        if (path.length() < 2) {
            return null;
        }
        char first = path.charAt(1);
        int endIndex;
        if (first == '{' || first == '[') {
            int closingIndex = findStructureEnd(path, 1);
            endIndex = closingIndex < 0 ? -1 : closingIndex + 1;
        } else if (first == '"') {
            endIndex = findStringEnd(path, 1);
        } else {
            endIndex = findLiteralEnd(path, 1);
        }
        if (endIndex < 0) {
            return null;
        }
        JsonNode value = parseLiteralValue(path.substring(1, endIndex));
        return value.isMissingNode() ? null : new ParsedDocument(value, endIndex);
    }

    /** 非有限数字保留 GJSON 数字节点语义。 */
    private JsonNode parseLiteralValue(String literal) {
        String normalized = literal.toLowerCase(Locale.ROOT);
        if ("inf".equals(normalized) || "+inf".equals(normalized)) {
            return JsonNodeFactory.instance.numberNode(Double.POSITIVE_INFINITY);
        }
        if ("-inf".equals(normalized)) {
            return JsonNodeFactory.instance.numberNode(Double.NEGATIVE_INFINITY);
        }
        if ("nan".equals(normalized)) {
            return JsonNodeFactory.instance.numberNode(Double.NaN);
        }
        try {
            String jsonLiteral = literal.startsWith("+") ? literal.substring(1) : literal;
            return OBJECT_MAPPER.readTree(jsonLiteral);
        } catch (JsonProcessingException exception) {
            return MissingNode.getInstance();
        }
    }

    /** GJSON 对点号和 pipe 后缀统一再次取值。 */
    private JsonNode resolveSuffix(JsonNode value,
                                   String suffix,
                                   BiFunction<JsonNode, String, JsonNode> pathResolver) {
        if (suffix.isEmpty()) {
            return value;
        }
        if (suffix.charAt(0) != '.' && suffix.charAt(0) != '|') {
            return MissingNode.getInstance();
        }
        return pathResolver.apply(value, suffix.substring(1));
    }

    /** 配对结构时忽略字符串内部括号。 */
    private int findStructureEnd(String path, int startIndex) {
        int depth = 0;
        boolean quoted = false;
        boolean escaped = false;
        for (int index = startIndex; index < path.length(); index++) {
            char character = path.charAt(index);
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
            if (character == '{' || character == '[' || character == '(') {
                depth++;
            } else if ((character == '}' || character == ']' || character == ')') && --depth == 0) {
                return index;
            }
        }
        return -1;
    }

    /** 字符串结束位置需跳过转义引号。 */
    private int findStringEnd(String path, int startIndex) {
        boolean escaped = false;
        for (int index = startIndex + 1; index < path.length(); index++) {
            char character = path.charAt(index);
            if (escaped) {
                escaped = false;
            } else if (character == '\\') {
                escaped = true;
            } else if (character == '"') {
                return index + 1;
            }
        }
        return -1;
    }

    /** 标量 literal 在路径分隔符前结束。 */
    private int findLiteralEnd(String path, int startIndex) {
        for (int index = startIndex; index < path.length(); index++) {
            char character = path.charAt(index);
            if (character == '|' || (character == '.' && !isDecimalPoint(path, index))) {
                return index;
            }
        }
        return path.length();
    }

    /** 数字小数点不能被识别为路径分隔符。 */
    private boolean isDecimalPoint(String path, int index) {
        return index > 0 && index + 1 < path.length()
                && Character.isDigit(path.charAt(index - 1))
                && Character.isDigit(path.charAt(index + 1));
    }

    /** 默认字段名取最后一个路径组件。 */
    private String nameOfLast(String path) {
        boolean escaped = false;
        for (int index = path.length() - 1; index >= 0; index--) {
            char character = path.charAt(index);
            if (character == '\\') {
                escaped = !escaped;
                continue;
            }
            if (!escaped && (character == '.' || character == '|')) {
                return path.substring(index + 1);
            }
            escaped = false;
        }
        return path;
    }

    /** 复杂末段统一使用下划线字段名。 */
    private boolean isSimpleName(String name) {
        for (int index = 0; index < name.length(); index++) {
            char character = name.charAt(index);
            if (character < ' ' || "[]{}()#|!".indexOf(character) >= 0) {
                return false;
            }
        }
        return true;
    }

    private static class SubSelector {
        private final String name;
        private final String path;

        SubSelector(String name, String path) {
            this.name = name;
            this.path = path;
        }
    }

    private static class ParsedDocument {
        private final JsonNode value;
        private final int endIndex;

        ParsedDocument(JsonNode value, int endIndex) {
            this.value = value;
            this.endIndex = endIndex;
        }
    }
}
