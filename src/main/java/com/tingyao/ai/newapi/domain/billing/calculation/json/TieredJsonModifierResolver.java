package com.tingyao.ai.newapi.domain.billing.calculation.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/** 执行计费请求探针使用的 GJSON 内置结果变换。 */
public class TieredJsonModifierResolver {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /** modifier 名称与参数在首个冒号处分离。 */
    public JsonNode resolve(JsonNode sourceNode,
                            String segment,
                            BiFunction<JsonNode, String, JsonNode> pathResolver) {
        int argumentSeparator = segment.indexOf(':');
        String name = argumentSeparator < 0 ? segment.substring(1) : segment.substring(1, argumentSeparator);
        String argument = argumentSeparator < 0 ? "" : segment.substring(argumentSeparator + 1).trim();
        return switch (name) {
            // 格式化类 modifier 不改变 JsonNode 的值语义。
            case "this", "pretty", "ugly", "valid" -> sourceNode;
            case "reverse" -> reverse(sourceNode);
            case "flatten" -> flatten(sourceNode, isDeepFlatten(argument));
            case "keys" -> keys(sourceNode);
            case "values" -> values(sourceNode);
            case "join" -> join(sourceNode);
            case "group" -> group(sourceNode);
            case "dig" -> dig(sourceNode, argument, pathResolver);
            case "tostr" -> TextNode.valueOf(sourceNode.toString());
            case "fromstr" -> fromString(sourceNode);
            default -> MissingNode.getInstance();
        };
    }

    /** reverse 同时支持数组与对象字段倒序。 */
    private JsonNode reverse(JsonNode sourceNode) {
        if (sourceNode.isArray()) {
            List<JsonNode> values = new ArrayList<>();
            sourceNode.forEach(values::add);
            Collections.reverse(values);
            return JsonNodeFactory.instance.arrayNode().addAll(values);
        }
        if (sourceNode.isObject()) {
            List<Map.Entry<String, JsonNode>> fields = new ArrayList<>();
            sourceNode.fields().forEachRemaining(fields::add);
            Collections.reverse(fields);
            ObjectNode result = JsonNodeFactory.instance.objectNode();
            fields.forEach(field -> result.set(field.getKey(), field.getValue()));
            return result;
        }
        return sourceNode;
    }

    /** deep 参数控制嵌套数组递归。 */
    private JsonNode flatten(JsonNode sourceNode, boolean deep) {
        if (!sourceNode.isArray()) {
            return sourceNode;
        }
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        for (JsonNode item : sourceNode) {
            if (!item.isArray()) {
                result.add(item);
                continue;
            }
            JsonNode flattenedItem = deep ? flatten(item, true) : item;
            flattenedItem.forEach(result::add);
        }
        return result;
    }

    /** group 按最长数组字段决定结果长度。 */
    private JsonNode group(JsonNode sourceNode) {
        if (!sourceNode.isObject()) {
            return MissingNode.getInstance();
        }
        List<Map.Entry<String, JsonNode>> arrayFields = new ArrayList<>();
        int resultSize = 0;
        java.util.Iterator<Map.Entry<String, JsonNode>> fields = sourceNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (field.getValue().isArray()) {
                arrayFields.add(field);
                resultSize = Math.max(resultSize, field.getValue().size());
            }
        }
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        for (int index = 0; index < resultSize; index++) {
            ObjectNode groupedItem = JsonNodeFactory.instance.objectNode();
            for (Map.Entry<String, JsonNode> field : arrayFields) {
                if (index < field.getValue().size()) {
                    groupedItem.set(field.getKey(), field.getValue().get(index));
                }
            }
            result.add(groupedItem);
        }
        return result;
    }

    /** dig 从当前节点开始递归收集。 */
    private JsonNode dig(JsonNode sourceNode,
                         String path,
                         BiFunction<JsonNode, String, JsonNode> pathResolver) {
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        collectDigResults(sourceNode, path, pathResolver, result);
        return result;
    }

    /** 每层先取值，再进入子容器。 */
    private void collectDigResults(JsonNode sourceNode,
                                   String path,
                                   BiFunction<JsonNode, String, JsonNode> pathResolver,
                                   ArrayNode result) {
        JsonNode resolvedNode = pathResolver.apply(sourceNode, path);
        if (!resolvedNode.isMissingNode()) {
            result.add(resolvedNode);
        }
        if (sourceNode.isContainerNode()) {
            sourceNode.elements().forEachRemaining(
                    childNode -> collectDigResults(childNode, path, pathResolver, result));
        }
    }

    private boolean isDeepFlatten(String argument) {
        return argument.replaceAll("\\s", "").contains("\"deep\":true");
    }

    /** 对象键保持原始遍历顺序。 */
    private JsonNode keys(JsonNode sourceNode) {
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        if (sourceNode.isObject()) {
            sourceNode.fieldNames().forEachRemaining(result::add);
        } else if (sourceNode.isArray()) {
            sourceNode.forEach(ignored -> result.addNull());
        }
        return result;
    }

    private JsonNode values(JsonNode sourceNode) {
        if (sourceNode.isArray()) {
            return sourceNode;
        }
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        if (sourceNode.isObject()) {
            sourceNode.elements().forEachRemaining(result::add);
        } else {
            result.add(sourceNode);
        }
        return result;
    }

    private JsonNode join(JsonNode sourceNode) {
        if (!sourceNode.isArray()) {
            return sourceNode;
        }
        // 默认用最后出现的值覆盖重复键，同时保留首次出现时的键顺序。
        Map<String, JsonNode> joinedFields = new LinkedHashMap<>();
        for (JsonNode item : sourceNode) {
            if (item.isObject()) {
                item.fields().forEachRemaining(field -> joinedFields.put(field.getKey(), field.getValue()));
            }
        }
        ObjectNode result = JsonNodeFactory.instance.objectNode();
        joinedFields.forEach(result::set);
        return result;
    }

    private JsonNode fromString(JsonNode sourceNode) {
        if (!sourceNode.isTextual()) {
            return MissingNode.getInstance();
        }
        try {
            return OBJECT_MAPPER.readTree(sourceNode.textValue());
        } catch (Exception exception) {
            return MissingNode.getInstance();
        }
    }
}
