package com.tingyao.ai.newapi.domain.billing.calculation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.tingyao.ai.newapi.domain.billing.calculation.json.TieredJsonDocumentResolver;
import com.tingyao.ai.newapi.domain.billing.calculation.json.TieredJsonModifierResolver;
import com.tingyao.ai.newapi.domain.billing.calculation.json.TieredJsonQueryResolver;

import java.util.ArrayList;
import java.util.List;

/** 计费探针使用的 GJSON 路径兼容解析器。 */
class TieredJsonPathResolver {

    private final TieredJsonDocumentResolver documentResolver = new TieredJsonDocumentResolver();
    private final TieredJsonModifierResolver modifierResolver = new TieredJsonModifierResolver();
    private final TieredJsonQueryResolver queryResolver = new TieredJsonQueryResolver();

    /** 依次执行文档构造、普通路径和 pipe。 */
    JsonNode resolve(JsonNode root, String path) {
        if (root == null || path == null || path.isBlank()) {
            return MissingNode.getInstance();
        }
        String normalizedPath = path.trim();
        if (documentResolver.supports(normalizedPath)) {
            return documentResolver.resolve(root, normalizedPath, this::resolve);
        }
        JsonNode current = root;
        for (String pipelinePath : splitPipeline(normalizedPath)) {
            current = resolvePath(current, pipelinePath);
            if (current.isMissingNode()) {
                return current;
            }
        }
        return current;
    }

    /** 普通点路径保留多结果数组形态。 */
    private JsonNode resolvePath(JsonNode root, String path) {
        List<JsonNode> currentNodes = List.of(root);
        List<String> segments = splitPath(path);
        for (int index = 0; index < segments.size(); index++) {
            String segment = segments.get(index);
            if ("#".equals(segment) && index + 1 < segments.size()) {
                // 中间 # 表示数组投影，末尾 # 才表示数组长度。
                currentNodes = retainArraysForProjection(currentNodes);
                if (currentNodes.isEmpty()) {
                    return MissingNode.getInstance();
                }
                continue;
            }
            currentNodes = resolveSegment(currentNodes, segment);
            if (currentNodes.isEmpty()) {
                return MissingNode.getInstance();
            }
        }
        if (currentNodes.size() == 1) {
            return currentNodes.get(0);
        }
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        result.addAll(currentNodes);
        return result;
    }

    /** 分派单个路径段的解析策略。 */
    private List<JsonNode> resolveSegment(List<JsonNode> sourceNodes, String segment) {
        List<JsonNode> result = new ArrayList<>();
        for (JsonNode sourceNode : sourceNodes) {
            if (documentResolver.supports(segment)) {
                resolveDocumentSegment(sourceNode, segment, result);
                continue;
            }
            if (isModifier(segment)) {
                JsonNode modifiedNode = modifierResolver.resolve(sourceNode, segment, this::resolve);
                if (!modifiedNode.isMissingNode()) {
                    result.add(modifiedNode);
                }
                continue;
            }
            if ("#".equals(segment)) {
                if (sourceNode.isArray()) {
                    result.add(JsonNodeFactory.instance.numberNode(sourceNode.size()));
                }
                continue;
            }
            if (isQuery(segment)) {
                List<JsonNode> queryResult = queryResolver.resolve(sourceNode, segment, this::resolve);
                if (queryResolver.collectsAllMatches(segment)) {
                    result.add(JsonNodeFactory.instance.arrayNode().addAll(queryResult));
                } else {
                    result.addAll(queryResult);
                }
                continue;
            }
            resolveBasicSegment(sourceNode, segment, result);
        }
        return result;
    }

    /** 标准井号投影只接受数组输入。 */
    private List<JsonNode> retainArraysForProjection(List<JsonNode> sourceNodes) {
        List<JsonNode> arrays = new ArrayList<>();
        for (JsonNode sourceNode : sourceNodes) {
            if (sourceNode.isArray()) {
                arrays.add(sourceNode);
            }
        }
        return arrays;
    }

    /** multipath 作用于数组时逐项构造。 */
    private void resolveDocumentSegment(JsonNode sourceNode, String segment, List<JsonNode> result) {
        if (!sourceNode.isArray()) {
            JsonNode document = documentResolver.resolve(sourceNode, segment, this::resolve);
            if (!document.isMissingNode()) {
                result.add(document);
            }
            return;
        }
        ArrayNode projectedDocuments = JsonNodeFactory.instance.arrayNode();
        for (JsonNode item : sourceNode) {
            JsonNode document = documentResolver.resolve(item, segment, this::resolve);
            if (!document.isMissingNode()) {
                projectedDocuments.add(document);
            }
        }
        result.add(projectedDocuments);
    }

    /** 普通字段支持数组投影和对象通配符。 */
    private void resolveBasicSegment(JsonNode sourceNode, String segment, List<JsonNode> result) {
        if (sourceNode.isArray()) {
            if (isArrayIndex(segment)) {
                JsonNode indexedNode = sourceNode.path(Integer.parseInt(segment));
                if (!indexedNode.isMissingNode()) {
                    result.add(indexedNode);
                }
                return;
            }
            // GJSON 对数组后的字段访问执行投影。
            ArrayNode projectedValues = JsonNodeFactory.instance.arrayNode();
            for (JsonNode item : sourceNode) {
                List<JsonNode> itemValues = new ArrayList<>();
                resolveBasicSegment(item, segment, itemValues);
                projectedValues.addAll(itemValues);
            }
            result.add(projectedValues);
            return;
        }
        if (!sourceNode.isObject()) {
            return;
        }
        if (containsWildcard(segment)) {
            java.util.Iterator<java.util.Map.Entry<String, JsonNode>> fields = sourceNode.fields();
            while (fields.hasNext()) {
                java.util.Map.Entry<String, JsonNode> entry = fields.next();
                if (globMatches(segment, entry.getKey())) {
                    result.add(entry.getValue());
                    break;
                }
            }
            return;
        }
        JsonNode childNode = sourceNode.path(segment);
        if (!childNode.isMissingNode()) {
            result.add(childNode);
        }
    }

    /** 点号仅在结构和字符串之外分段。 */
    private List<String> splitPath(String path) {
        List<String> segments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean escaped = false;
        boolean quoted = false;
        int structureDepth = 0;
        for (int index = 0; index < path.length(); index++) {
            char character = path.charAt(index);
            if (escaped) {
                current.append(character);
                escaped = false;
                continue;
            }
            if (character == '\\') {
                escaped = true;
                continue;
            }
            if (character == '"') {
                quoted = !quoted;
                current.append(character);
                continue;
            }
            if (!quoted && (character == '(' || character == '[' || character == '{')) {
                structureDepth++;
            } else if (!quoted && (character == ')' || character == ']' || character == '}')) {
                structureDepth--;
            }
            if (character == '.' && !quoted && structureDepth == 0) {
                segments.add(current.toString());
                current.setLength(0);
            } else {
                current.append(character);
            }
        }
        if (escaped) {
            current.append('\\');
        }
        segments.add(current.toString());
        return segments;
    }

    /** pipe 在前一阶段结果形成后再执行路径，不能按普通点投影处理。 */
    private List<String> splitPipeline(String path) {
        List<String> stages = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean escaped = false;
        boolean quoted = false;
        int structureDepth = 0;
        for (int index = 0; index < path.length(); index++) {
            char character = path.charAt(index);
            if (escaped) {
                current.append('\\').append(character);
                escaped = false;
                continue;
            }
            if (character == '\\') {
                escaped = true;
                continue;
            }
            if (character == '"') {
                quoted = !quoted;
            } else if (!quoted && (character == '(' || character == '[' || character == '{')) {
                structureDepth++;
            } else if (!quoted && (character == ')' || character == ']' || character == '}')) {
                structureDepth--;
            }
            if (character == '|' && !quoted && structureDepth == 0) {
                stages.add(current.toString());
                current.setLength(0);
            } else {
                current.append(character);
            }
        }
        if (escaped) {
            current.append('\\');
        }
        stages.add(current.toString());
        return stages;
    }

    /** 查询段固定以井号左括号开始。 */
    private boolean isQuery(String segment) {
        return segment.startsWith("#(");
    }

    private boolean isModifier(String segment) {
        return segment.startsWith("@") && segment.length() > 1;
    }

    /** 数组下标只接受非负十进制整数。 */
    private boolean isArrayIndex(String segment) {
        return !segment.isEmpty() && segment.chars().allMatch(Character::isDigit);
    }

    /** 星号与问号均触发字段通配。 */
    private boolean containsWildcard(String segment) {
        return segment.indexOf('*') >= 0 || segment.indexOf('?') >= 0;
    }

    /** 通配符匹配使用动态规划避免回溯。 */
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

}
