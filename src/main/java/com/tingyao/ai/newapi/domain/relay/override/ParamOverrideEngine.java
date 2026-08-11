package com.tingyao.ai.newapi.domain.relay.override;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class ParamOverrideEngine {

    private final ObjectMapper objectMapper;

    public ParamOverrideEngine(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 每次上游尝试独立应用覆盖。
     * 防止重试污染原始请求。
     */
    public RelayOverrideResult apply(RelayOverrideContext relayContext, JsonNode requestBody) {
        ObjectNode overrideNode = buildEffectiveOverride(relayContext);
        if (overrideNode.isEmpty()) {
            relayContext.setParamOverrideAudit(List.of());
            return new RelayOverrideResult(requestBody, Map.of());
        }
        JsonNode workingBody = requestBody.deepCopy();
        // Go 在参数覆盖启用时以渠道 header_override 副本作为最终运行时头集合。
        Map<String, String> runtimeHeaders = readConfiguredHeaderOverrides(
                relayContext.getSelectedChannel().getHeaderOverride());
        ParamOverrideAuditRecorder auditRecorder = new ParamOverrideAuditRecorder();
        JsonNode operations = overrideNode.get("operations");
        applyLegacyOverrides(workingBody, overrideNode, auditRecorder);
        if (operations == null) {
            relayContext.setParamOverrideAudit(auditRecorder.lines());
            return new RelayOverrideResult(workingBody, runtimeHeaders, true);
        }
        if (!operations.isArray()) {
            throw invalid("param override operations must be an array");
        }
        for (JsonNode operation : operations) {
            applyOperation(workingBody, runtimeHeaders, relayContext, operation, auditRecorder);
        }
        relayContext.setParamOverrideAudit(auditRecorder.lines());
        return new RelayOverrideResult(workingBody, runtimeHeaders, true);
    }

    /**
     * 对齐 Go ApplyChannelAffinityOverrideTemplate：channel param_override 为基底，亲和模板叠加；
     * 普通字段不覆盖 channel 原值，operations 特殊处理为模板操作先执行、channel 操作后执行。
     */
    private ObjectNode buildEffectiveOverride(RelayOverrideContext relayContext) {
        String configuredOverride = relayContext.getSelectedChannel().getParamOverride();
        ObjectNode base = configuredOverride == null || configuredOverride.isBlank()
                ? objectMapper.createObjectNode()
                : readObject(configuredOverride, "param override");
        Object template = relayContext.getParamOverrideTemplate();
        ObjectNode templateNode = readTemplateObject(template);
        if (templateNode == null || templateNode.isEmpty()) {
            return base;
        }
        return mergeChannelAffinityTemplate(base, templateNode);
    }

    private ObjectNode readTemplateObject(Object template) {
        if (template == null) {
            return null;
        }
        JsonNode node = template instanceof JsonNode jsonNode
                ? jsonNode
                : objectMapper.valueToTree(template);
        if (!(node instanceof ObjectNode objectNode)) {
            throw invalid("channel affinity param override template must be an object");
        }
        return objectNode;
    }

    private ObjectNode mergeChannelAffinityTemplate(ObjectNode base, ObjectNode templateNode) {
        ObjectNode merged = base.deepCopy();
        Iterator<Map.Entry<String, JsonNode>> fields = templateNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String key = field.getKey();
            if ("operations".equalsIgnoreCase(key) && field.getValue().isArray()) {
                mergeOperations(merged, field.getValue());
                continue;
            }
            if (!merged.has(key)) {
                merged.set(key, field.getValue().deepCopy());
            }
        }
        return merged;
    }

    private void mergeOperations(ObjectNode merged, JsonNode templateOperations) {
        JsonNode baseOperations = merged.get("operations");
        ArrayNode operations = objectMapper.createArrayNode();
        templateOperations.forEach(operation -> operations.add(operation.deepCopy()));
        if (baseOperations != null && baseOperations.isArray()) {
            baseOperations.forEach(operation -> operations.add(operation.deepCopy()));
        }
        merged.set("operations", operations);
    }

    private void applyLegacyOverrides(JsonNode requestBody, ObjectNode overrideNode,
                                      ParamOverrideAuditRecorder auditRecorder) {
        if (!(requestBody instanceof ObjectNode requestObject)) {
            throw invalid("param override requires an object request body");
        }
        Iterator<Map.Entry<String, JsonNode>> fields = overrideNode.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (!"operations".equals(field.getKey())) {
                requestObject.set(field.getKey(), field.getValue().deepCopy());
                auditRecorder.record("set", field.getKey(), "", "", field.getValue());
            }
        }
    }

    /**
     * operations 按配置顺序执行。
     * 顺序是渠道规则的一部分。
     */
    private void applyOperation(JsonNode requestBody,
                                Map<String, String> runtimeHeaders,
                                RelayOverrideContext relayContext,
                                JsonNode operation,
                                ParamOverrideAuditRecorder auditRecorder) {
        if (!operation.isObject()) {
            throw invalid("param override operation must be an object");
        }
        String mode = requiredText(operation, "mode", "param override operation mode is required");
        if (!matchesConditions(requestBody, runtimeHeaders, relayContext, operation)) {
            return;
        }
        switch (mode) {
            case "set" -> setValues(requestBody, operation, auditRecorder);
            case "delete" -> deleteValues(requestBody, operation, auditRecorder);
            case "copy" -> copyOrMove(requestBody, operation, false, auditRecorder);
            case "move" -> copyOrMove(requestBody, operation, true, auditRecorder);
            case "prepend" -> modifyValues(requestBody, operation, true, auditRecorder);
            case "append" -> modifyValues(requestBody, operation, false, auditRecorder);
            case "trim_prefix", "trim_suffix", "ensure_prefix", "ensure_suffix", "trim_space", "to_lower", "to_upper", "replace", "regex_replace" -> transformValues(requestBody, operation, mode, auditRecorder);
            case "return_error" -> {
                auditRecorder.record(mode, textValue(operation, "path"), "", "", operation.get("value"));
                throwReturnError(operation.get("value"));
            }
            case "prune_objects" -> pruneObjects(requestBody, runtimeHeaders, operation, relayContext);
            case "set_header" -> setRuntimeHeader(runtimeHeaders, operation, relayContext);
            case "delete_header" -> runtimeHeaders.remove(normalizeHeader(requiredText(operation, "path", "header name is required")));
            case "copy_header" -> copyOrMoveHeader(runtimeHeaders, operation, relayContext, false);
            case "move_header" -> copyOrMoveHeader(runtimeHeaders, operation, relayContext, true);
            case "pass_headers" -> passHeaders(runtimeHeaders, operation, relayContext);
            case "sync_fields" -> syncFields(requestBody, runtimeHeaders, operation, relayContext);
            default -> throw invalid("unknown param override operation: " + mode);
        }
    }

    private void setValues(JsonNode requestBody, JsonNode operation, ParamOverrideAuditRecorder auditRecorder) {
        JsonNode value = operation.get("value");
        for (PathTarget target : resolveTargets(requestBody, requiredText(operation, "path", "set path is required"), true)) {
            if (!operation.path("keep_origin").asBoolean(false) || target.currentValue() == null) {
                target.set(value == null ? objectMapper.nullNode() : value.deepCopy());
                auditRecorder.record("set", target.path(), "", "", value);
            }
        }
    }

    /**
     * 删除数组元素时保留 Go 的压缩语义。
     * 目标不存在时保持幂等。
     */
    private void deleteValues(JsonNode requestBody, JsonNode operation, ParamOverrideAuditRecorder auditRecorder) {
        List<PathTarget> targets = resolveTargets(requestBody,
                requiredText(operation, "path", "delete path is required"), false);
        for (PathTarget target : targets) {
            if (target.currentValue() != null) {
                target.remove();
                auditRecorder.record("delete", target.path(), "", "", null);
            }
        }
    }

    private void copyOrMove(JsonNode requestBody, JsonNode operation, boolean move,
                            ParamOverrideAuditRecorder auditRecorder) {
        String sourcePath = requiredText(operation, "from", "source path is required");
        String targetPath = requiredText(operation, "to", "target path is required");
        JsonNode source = readPath(requestBody, sourcePath);
        if (source == null) {
            throw invalid("source path does not exist: " + sourcePath);
        }
        for (PathTarget target : resolveTargets(requestBody, targetPath, true)) {
            target.set(source.deepCopy());
        }
        if (move) {
            for (PathTarget target : resolveTargets(requestBody, sourcePath, false)) {
                target.remove();
            }
        }
        auditRecorder.record(move ? "move" : "copy", "", sourcePath, targetPath, null);
    }

    /**
     * append/prepend 依据目标类型处理。
     * 对象字段遵循 keep_origin。
     */
    private void modifyValues(JsonNode requestBody, JsonNode operation, boolean prepend,
                              ParamOverrideAuditRecorder auditRecorder) {
        JsonNode value = operation.get("value");
        for (PathTarget target : resolveTargets(requestBody, requiredText(operation, "path", "operation path is required"), false)) {
            JsonNode current = target.currentValue();
            if (current instanceof ArrayNode arrayNode) {
                ArrayNode additions = objectMapper.createArrayNode();
                if (value != null && value.isArray()) {
                    value.forEach(item -> additions.add(item.deepCopy()));
                } else {
                    additions.add(value == null ? objectMapper.nullNode() : value.deepCopy());
                }
                if (prepend) {
                    additions.addAll(arrayNode);
                    target.set(additions);
                } else {
                    arrayNode.addAll(additions);
                }
                auditRecorder.record(prepend ? "prepend" : "append", target.path(), "", "", value);
                continue;
            }
            if (current != null && current.isTextual()) {
                String text = value == null ? "null" : value.isTextual() ? value.textValue() : value.toString();
                target.set(objectMapper.getNodeFactory().textNode(prepend ? text + current.textValue() : current.textValue() + text));
                auditRecorder.record(prepend ? "prepend" : "append", target.path(), "", "", value);
                continue;
            }
            if (current instanceof ObjectNode currentObject && value instanceof ObjectNode valueObject) {
                mergeObjects(currentObject, valueObject, operation.path("keep_origin").asBoolean(false));
                auditRecorder.record(prepend ? "prepend" : "append", target.path(), "", "", value);
                continue;
            }
            throw invalid("operation does not support the target value type");
        }
    }

    private void transformValues(JsonNode requestBody, JsonNode operation, String mode,
                                 ParamOverrideAuditRecorder auditRecorder) {
        String path = requiredText(operation, "path", "operation path is required");
        for (PathTarget target : resolveTargets(requestBody, path, false)) {
            JsonNode current = target.currentValue();
            if (current == null || !current.isTextual()) {
                throw invalid("string operation requires a string target");
            }
            String value = current.textValue();
            String replacement = switch (mode) {
                case "trim_prefix" -> value.startsWith(textValue(operation, "value")) ? value.substring(textValue(operation, "value").length()) : value;
                case "trim_suffix" -> value.endsWith(textValue(operation, "value")) ? value.substring(0, value.length() - textValue(operation, "value").length()) : value;
                case "ensure_prefix" -> value.startsWith(requiredText(operation, "value", "prefix is required")) ? value : textValue(operation, "value") + value;
                case "ensure_suffix" -> value.endsWith(requiredText(operation, "value", "suffix is required")) ? value : value + textValue(operation, "value");
                case "trim_space" -> value.trim();
                case "to_lower" -> value.toLowerCase(Locale.ROOT);
                case "to_upper" -> value.toUpperCase(Locale.ROOT);
                case "replace" -> value.replace(requiredText(operation, "from", "replace source is required"), textValue(operation, "to"));
                case "regex_replace" -> Pattern.compile(requiredText(operation, "from", "regex pattern is required")).matcher(value).replaceAll(textValue(operation, "to"));
                default -> throw invalid("unknown string operation: " + mode);
            };
            target.set(objectMapper.getNodeFactory().textNode(replacement));
            auditRecorder.record(mode, target.path(), textValue(operation, "from"), textValue(operation, "to"),
                    operation.get("value"));
        }
    }

    /**
     * 参数规则可形成运行时 header。
     * 最终渠道 header 随后覆盖它。
     */
    private void setRuntimeHeader(Map<String, String> runtimeHeaders, JsonNode operation, RelayOverrideContext relayContext) {
        String name = normalizeHeader(requiredText(operation, "path", "header name is required"));
        String configuredValue = runtimeHeaders.get(name);
        if (operation.path("keep_origin").asBoolean(false)
                && configuredValue != null && !configuredValue.isBlank()) {
            return;
        }
        JsonNode configuredHeaderValue = operation.get("value");
        if (configuredHeaderValue == null) {
            throw invalid("header value is required");
        }
        String resolvedValue = resolveRuntimeHeaderValue(runtimeHeaders, relayContext, name, configuredHeaderValue);
        if (resolvedValue == null || resolvedValue.isBlank()) {
            runtimeHeaders.remove(name);
        } else {
            runtimeHeaders.put(name, resolvedValue);
        }
    }

    private String resolveRuntimeHeaderValue(Map<String, String> runtimeHeaders,
                                             RelayOverrideContext relayContext,
                                             String headerName,
                                             JsonNode configuredValue) {
        if (!(configuredValue instanceof ObjectNode mapping)) {
            String value = configuredValue.isNull() ? null
                    : configuredValue.isTextual() ? configuredValue.textValue() : configuredValue.asText();
            if (value == null) {
                throw invalid("header value is required");
            }
            return value.trim().isEmpty() ? null : value.trim();
        }
        if (mapping.isEmpty()) {
            throw invalid("header value mapping cannot be empty");
        }
        String sourceValue = lookupHeader(runtimeHeaders, relayContext, headerName);
        List<String> sourceTokens = splitHeaderTokens(sourceValue);
        List<String> resultTokens = new ArrayList<>();
        boolean keepOnlyDeclared = mapping.path("$keep_only_declared").isBoolean()
                && mapping.path("$keep_only_declared").booleanValue();
        JsonNode wildcardValue = mapping.get("*");
        for (String token : sourceTokens) {
            JsonNode replacement = mapping.get(token);
            if (replacement == null && wildcardValue != null && !keepOnlyDeclared) {
                replacement = wildcardValue;
            }
            if (replacement == null) {
                if (!keepOnlyDeclared) {
                    resultTokens.add(token);
                }
                continue;
            }
            resultTokens.addAll(parseHeaderReplacementTokens(replacement));
        }
        resultTokens.addAll(parseHeaderReplacementTokens(mapping.get("$append")));
        return String.join(",", new LinkedHashSet<>(resultTokens));
    }

    private List<String> parseHeaderReplacementTokens(JsonNode value) {
        if (value == null || value.isNull()) {
            return List.of();
        }
        if (value.isArray()) {
            List<String> tokens = new ArrayList<>();
            value.forEach(item -> tokens.addAll(parseHeaderReplacementTokens(item)));
            return List.copyOf(new LinkedHashSet<>(tokens));
        }
        if (value.isObject()) {
            throw invalid("header replacement value must be string, array or null");
        }
        return splitHeaderTokens(value.asText());
    }

    private List<String> splitHeaderTokens(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        for (String item : value.split(",")) {
            String token = item.trim();
            if (!token.isEmpty() && !tokens.contains(token)) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    private void copyOrMoveHeader(Map<String, String> runtimeHeaders, JsonNode operation, RelayOverrideContext relayContext, boolean move) {
        String from = normalizeHeader(requiredText(operation, "from", "source header is required"));
        String to = normalizeHeader(requiredText(operation, "to", "target header is required"));
        String source = lookupHeader(runtimeHeaders, relayContext, from);
        if (source == null) {
            return;
        }
        if (!operation.path("keep_origin").asBoolean(false) || lookupHeader(runtimeHeaders, relayContext, to) == null) {
            runtimeHeaders.put(to, source);
        }
        if (move) {
            runtimeHeaders.remove(from);
        }
    }

    /**
     * pass_headers 只读取调用方请求头。
     * 不会复制此前写入的运行时头。
     */
    private void passHeaders(Map<String, String> runtimeHeaders, JsonNode operation, RelayOverrideContext relayContext) {
        JsonNode names = operation.get("value");
        if (names == null || !names.isArray()) {
            throw invalid("pass_headers value must be an array");
        }
        for (JsonNode nameNode : names) {
            if (!nameNode.isTextual()) {
                throw invalid("pass_headers name must be a string");
            }
            String name = normalizeHeader(nameNode.textValue());
            String value = lookupHeader(Map.of(), relayContext, name);
            if (value != null && (!operation.path("keep_origin").asBoolean(false) || !runtimeHeaders.containsKey(name))) {
                runtimeHeaders.put(name, value);
            }
        }
    }

    /**
     * sync_fields 只补齐缺失的一侧。
     * 双方存在时不覆盖已有值。
     */
    private void syncFields(JsonNode requestBody,
                            Map<String, String> runtimeHeaders,
                            JsonNode operation,
                            RelayOverrideContext relayContext) {
        SyncTarget from = parseSyncTarget(requiredText(operation, "from", "sync source is required"));
        SyncTarget to = parseSyncTarget(requiredText(operation, "to", "sync target is required"));
        JsonNode fromValue = readSyncValue(requestBody, runtimeHeaders, relayContext, from);
        JsonNode toValue = readSyncValue(requestBody, runtimeHeaders, relayContext, to);
        if (fromValue != null && toValue == null) {
            writeSyncValue(requestBody, runtimeHeaders, to, fromValue);
        } else if (toValue != null && fromValue == null) {
            writeSyncValue(requestBody, runtimeHeaders, from, toValue);
        }
    }

    /**
     * prune_objects 仅移除嵌套对象。
     * 根对象本身始终保留。
     */
    private void pruneObjects(JsonNode requestBody, Map<String, String> runtimeHeaders,
                              JsonNode operation, RelayOverrideContext relayContext) {
        PruneOptions options = parsePruneOptions(operation.get("value"));
        String path = textValue(operation, "path");
        JsonNode target = path.isBlank() ? requestBody : readPath(requestBody, path);
        if (target != null) {
            pruneNode(target, options, runtimeHeaders, relayContext, true);
        }
    }

    private boolean pruneNode(JsonNode node, PruneOptions options, Map<String, String> runtimeHeaders,
                              RelayOverrideContext relayContext, boolean root) {
        if (node instanceof ArrayNode arrayNode) {
            for (int index = arrayNode.size() - 1; index >= 0; index--) {
                if (pruneNode(arrayNode.get(index), options, runtimeHeaders, relayContext, false)) {
                    arrayNode.remove(index);
                }
            }
            return false;
        }
        if (!(node instanceof ObjectNode objectNode)) {
            return false;
        }
        if (!root && matchesConditions(objectNode, runtimeHeaders, relayContext, options.operationNode())) {
            return true;
        }
        if (options.recursive()) {
            Iterator<Map.Entry<String, JsonNode>> fields = objectNode.fields();
            List<String> droppedFields = new ArrayList<>();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                if (pruneNode(field.getValue(), options, runtimeHeaders, relayContext, false)) {
                    droppedFields.add(field.getKey());
                }
            }
            droppedFields.forEach(objectNode::remove);
        }
        return false;
    }

    private PruneOptions parsePruneOptions(JsonNode value) {
        if (value == null || value.isNull()) {
            throw invalid("prune_objects value is required");
        }
        ObjectNode operation = objectMapper.createObjectNode();
        ArrayNode conditions = operation.putArray("conditions");
        boolean recursive = true;
        if (value.isTextual()) {
            addCondition(conditions, "type", "full", objectMapper.getNodeFactory().textNode(value.textValue()), false, false);
        } else if (value instanceof ObjectNode objectNode) {
            recursive = !objectNode.has("recursive") || objectNode.path("recursive").asBoolean(true);
            operation.put("logic", objectNode.path("logic").asText("AND"));
            appendConditions(conditions, objectNode.get("conditions"));
            JsonNode where = objectNode.get("where");
            if (where instanceof ObjectNode whereObject) {
                whereObject.fields().forEachRemaining(field ->
                        addCondition(conditions, field.getKey(), "full", field.getValue(), false, false));
            } else if (where != null) {
                throw invalid("prune_objects where must be an object");
            }
            if (objectNode.has("type")) {
                addCondition(conditions, "type", "full", objectNode.get("type"), false, false);
            }
        } else {
            throw invalid("prune_objects value must be a string or object");
        }
        if (conditions.isEmpty()) {
            throw invalid("prune_objects conditions are required");
        }
        return new PruneOptions(operation, recursive);
    }

    private void appendConditions(ArrayNode target, JsonNode source) {
        if (source == null) {
            return;
        }
        if (source.isArray()) {
            source.forEach(condition -> {
                if (!condition.isObject()) {
                    throw invalid("prune_objects condition must be an object");
                }
                target.add(condition.deepCopy());
            });
            return;
        }
        if (source instanceof ObjectNode objectNode) {
            objectNode.fields().forEachRemaining(field ->
                    addCondition(target, field.getKey(), "full", field.getValue(), false, false));
            return;
        }
        throw invalid("prune_objects conditions must be an array or object");
    }

    private void addCondition(ArrayNode target,
                              String path,
                              String mode,
                              JsonNode value,
                              boolean invert,
                              boolean passMissingKey) {
        ObjectNode condition = target.addObject();
        condition.put("path", path);
        condition.put("mode", mode);
        condition.set("value", value.deepCopy());
        if (invert) {
            condition.put("invert", true);
        }
        if (passMissingKey) {
            condition.put("pass_missing_key", true);
        }
    }

    private SyncTarget parseSyncTarget(String specification) {
        int separator = specification.indexOf(':');
        if (separator < 0) {
            return new SyncTarget("json", specification.trim());
        }
        String kind = specification.substring(0, separator).trim().toLowerCase(Locale.ROOT);
        String key = specification.substring(separator + 1).trim();
        if (key.isEmpty() || !Set.of("json", "body", "header").contains(kind)) {
            throw invalid("sync_fields target is invalid: " + specification);
        }
        return new SyncTarget("body".equals(kind) ? "json" : kind, key);
    }

    private JsonNode readSyncValue(JsonNode requestBody,
                                   Map<String, String> runtimeHeaders,
                                   RelayOverrideContext relayContext,
                                   SyncTarget target) {
        if ("json".equals(target.kind())) {
            JsonNode value = readPath(requestBody, target.key());
            return value == null || value.isNull() || value.isTextual() && value.textValue().isBlank() ? null : value;
        }
        String value = lookupHeader(runtimeHeaders, relayContext, target.key());
        return value == null || value.isBlank() ? null : objectMapper.getNodeFactory().textNode(value);
    }

    private void writeSyncValue(JsonNode requestBody,
                                Map<String, String> runtimeHeaders,
                                SyncTarget target,
                                JsonNode value) {
        if ("json".equals(target.kind())) {
            for (PathTarget pathTarget : resolveTargets(requestBody, target.key(), true)) {
                pathTarget.set(value.deepCopy());
            }
            return;
        }
        runtimeHeaders.put(normalizeHeader(target.key()), value.asText());
    }

    private boolean matchesConditions(JsonNode requestBody, Map<String, String> runtimeHeaders,
                                      RelayOverrideContext relayContext, JsonNode operation) {
        JsonNode conditions = operation.get("conditions");
        if (conditions == null || conditions.isEmpty()) {
            return true;
        }
        if (!conditions.isArray()) {
            throw invalid("param override conditions must be an array");
        }
        boolean useAnd = "AND".equalsIgnoreCase(operation.path("logic").asText("OR"));
        boolean result = useAnd;
        for (JsonNode condition : conditions) {
            boolean matched = matchesCondition(requestBody, runtimeHeaders, relayContext, condition);
            if (useAnd) {
                result &= matched;
            } else {
                result |= matched;
            }
        }
        return result;
    }

    /**
     * 条件优先读取正文，再读取运行时上下文。
     * 与 Go 的同名路径回退一致。
     */
    private boolean matchesCondition(JsonNode requestBody, Map<String, String> runtimeHeaders,
                                     RelayOverrideContext relayContext, JsonNode condition) {
        String path = requiredText(condition, "path", "condition path is required");
        JsonNode actual = readPath(requestBody, path);
        if (actual == null) {
            actual = readPath(buildContext(relayContext, runtimeHeaders), path);
        }
        boolean matched;
        if (actual == null) {
            matched = condition.path("pass_missing_key").asBoolean(false);
        } else {
            JsonNode expected = condition.get("value");
            matched = compareCondition(actual, expected, condition.path("mode").asText("full"));
        }
        return condition.path("invert").asBoolean(false) ? !matched : matched;
    }

    private boolean compareCondition(JsonNode actual, JsonNode expected, String mode) {
        if ("full".equals(mode)) {
            return actual.equals(expected);
        }
        if ("prefix".equals(mode)) {
            return actual.asText().startsWith(expected.asText());
        }
        if ("suffix".equals(mode)) {
            return actual.asText().endsWith(expected.asText());
        }
        if ("contains".equals(mode)) {
            return actual.asText().contains(expected.asText());
        }
        if (!actual.isNumber() || expected == null || !expected.isNumber()) {
            throw invalid("numeric condition requires numeric values");
        }
        int comparison = actual.decimalValue().compareTo(expected.decimalValue());
        return switch (mode) {
            case "gt" -> comparison > 0;
            case "gte" -> comparison >= 0;
            case "lt" -> comparison < 0;
            case "lte" -> comparison <= 0;
            default -> throw invalid("unsupported condition mode: " + mode);
        };
    }

    /**
     * 上下文仅放规则需要的非敏感元数据。
     * 请求头值独立用于 header 操作。
     */
    private ObjectNode buildContext(RelayOverrideContext relayContext, Map<String, String> runtimeHeaders) {
        ObjectNode context = objectMapper.createObjectNode();
        context.put("model", relayContext.getUpstreamModel());
        context.put("upstream_model", relayContext.getUpstreamModel());
        context.put("original_model", relayContext.getRequestModel());
        context.put("request_path", relayContext.getRequestPath());
        context.put("retry_index", relayContext.getRetryIndex());
        context.put("is_retry", relayContext.getRetryIndex() > 0);
        Map<String, String> requestHeaders = new LinkedHashMap<>();
        relayContext.getRequestHeaders().forEach((name, value) ->
                requestHeaders.put(normalizeHeader(name), value));
        context.set("request_headers", objectMapper.valueToTree(requestHeaders));
        context.set("header_override", objectMapper.valueToTree(runtimeHeaders));
        return context;
    }

    private List<PathTarget> resolveTargets(JsonNode root, String path, boolean createMissing) {
        List<String> segments = parsePath(path);
        if (segments.isEmpty()) {
            throw invalid("operation path is required");
        }
        List<PathTarget> targets = new ArrayList<>();
        collectTargets(root, segments, 0, createMissing, targets, "");
        return targets;
    }

    /**
     * 通配符只展开已有节点。
     * 普通 set 可以创建缺失对象。
     */
    private void collectTargets(JsonNode current, List<String> segments, int index, boolean createMissing,
                                List<PathTarget> targets, String resolvedPrefix) {
        String segment = segments.get(index);
        boolean last = index == segments.size() - 1;
        if ("*".equals(segment)) {
            if (current instanceof ObjectNode objectNode) {
                objectNode.fieldNames().forEachRemaining(name ->
                        collectWildcardTarget(objectNode, name, segments, index, targets, resolvedPrefix));
            } else if (current instanceof ArrayNode arrayNode) {
                for (int arrayIndex = 0; arrayIndex < arrayNode.size(); arrayIndex++) {
                    collectWildcardTarget(arrayNode, arrayIndex, segments, index, targets, resolvedPrefix);
                }
            }
            return;
        }
        if (current instanceof ObjectNode objectNode) {
            JsonNode child = objectNode.get(segment);
            String resolvedPath = appendPath(resolvedPrefix, segment);
            if (last) {
                targets.add(PathTarget.object(objectNode, segment, resolvedPath));
            } else if (child != null) {
                collectTargets(child, segments, index + 1, createMissing, targets, resolvedPath);
            } else if (createMissing) {
                ObjectNode next = objectMapper.createObjectNode();
                objectNode.set(segment, next);
                collectTargets(next, segments, index + 1, true, targets, resolvedPath);
            }
            return;
        }
        if (current instanceof ArrayNode arrayNode) {
            int arrayIndex = resolveArrayIndex(segment, arrayNode.size());
            if (arrayIndex < 0) {
                throw invalid("array path index is invalid: " + segment);
            }
            String resolvedPath = appendPath(resolvedPrefix, String.valueOf(arrayIndex));
            if (last) {
                targets.add(PathTarget.array(arrayNode, arrayIndex, resolvedPath));
            } else if (arrayIndex < arrayNode.size()) {
                collectTargets(arrayNode.get(arrayIndex), segments, index + 1, createMissing, targets, resolvedPath);
            }
            return;
        }
        throw invalid("operation path does not point to an object or array");
    }

    private void collectWildcardTarget(ObjectNode parent, String name, List<String> segments, int index,
                                       List<PathTarget> targets, String resolvedPrefix) {
        String resolvedPath = appendPath(resolvedPrefix, name);
        if (index == segments.size() - 1) {
            targets.add(PathTarget.object(parent, name, resolvedPath));
        } else {
            collectTargets(parent.get(name), segments, index + 1, false, targets, resolvedPath);
        }
    }

    private void collectWildcardTarget(ArrayNode parent, int arrayIndex, List<String> segments, int index,
                                       List<PathTarget> targets, String resolvedPrefix) {
        String resolvedPath = appendPath(resolvedPrefix, String.valueOf(arrayIndex));
        if (index == segments.size() - 1) {
            targets.add(PathTarget.array(parent, arrayIndex, resolvedPath));
        } else {
            collectTargets(parent.get(arrayIndex), segments, index + 1, false, targets, resolvedPath);
        }
    }

    private String appendPath(String prefix, String segment) {
        return prefix == null || prefix.isBlank() ? segment : prefix + "." + segment;
    }

    private JsonNode readPath(JsonNode root, String path) {
        JsonNode current = root;
        for (String segment : parsePath(path)) {
            if (current instanceof ObjectNode objectNode) {
                current = objectNode.get(segment);
            } else if (current instanceof ArrayNode arrayNode) {
                int index = resolveArrayIndex(segment, arrayNode.size());
                current = index >= 0 && index < arrayNode.size() ? arrayNode.get(index) : null;
            } else {
                return null;
            }
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    /**
     * 配置路径使用 Go 风格点号分隔。
     * 负数数组下标由运行时解析。
     */
    private List<String> parsePath(String path) {
        if (path == null || path.isBlank()) {
            return List.of();
        }
        return List.of(path.split("\\."));
    }

    private int resolveArrayIndex(String segment, int size) {
        try {
            int index = Integer.parseInt(segment);
            if (index < 0) {
                index = size + index;
            }
            return index;
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    /**
     * 管理端已校验 JSON，但运行时仍 fail closed。
     * 配置损坏不能请求上游。
     */
    private ObjectNode readObject(String json, String valueName) {
        try {
            JsonNode node = objectMapper.readTree(json);
            if (!(node instanceof ObjectNode objectNode)) {
                throw invalid(valueName + " must be a JSON object");
            }
            return objectNode;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw invalid(valueName + " is invalid JSON");
        }
    }

    private Map<String, String> readConfiguredHeaderOverrides(String configuredOverride) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (configuredOverride == null || configuredOverride.isBlank()) {
            return headers;
        }
        ObjectNode root = readObject(configuredOverride, "header override");
        root.fields().forEachRemaining(field -> {
            if (!field.getValue().isTextual()) {
                throw invalid("header override value must be a string");
            }
            headers.put(normalizeHeader(field.getKey()), field.getValue().textValue());
        });
        return headers;
    }

    private void throwReturnError(JsonNode value) {
        String message = value == null ? null : value.isTextual() ? value.textValue() : value.path("message").asText(value.path("msg").asText(null));
        if (message == null || message.isBlank()) {
            throw invalid("return_error message is required");
        }
        int statusCode = value != null && value.isObject()
                ? value.path("status_code").asInt(value.path("status").asInt(400))
                : 400;
        if (statusCode < 100 || statusCode > 511) {
            throw invalid("return_error status code is out of range");
        }
        throw new BusinessException(ErrorCode.INVALID_ARGUMENT, message, statusCode);
    }

    private void mergeObjects(ObjectNode target, ObjectNode source, boolean keepOrigin) {
        Iterator<Map.Entry<String, JsonNode>> fields = source.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            if (!keepOrigin || !target.has(field.getKey())) {
                target.set(field.getKey(), field.getValue().deepCopy());
            }
        }
    }

    private String lookupHeader(Map<String, String> runtimeHeaders, RelayOverrideContext relayContext, String name) {
        String runtimeValue = runtimeHeaders.get(name);
        if (runtimeValue != null) {
            return runtimeValue;
        }
        return relayContext.getRequestHeaders().entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
    }

    /**
     * header 名统一小写用于覆盖比较。
     * 实际出站由 HttpHeaders 处理大小写。
     */
    private String normalizeHeader(String headerName) {
        if (headerName == null || headerName.isBlank()) {
            throw invalid("header name is required");
        }
        return headerName.trim().toLowerCase(Locale.ROOT);
    }

    private String requiredText(JsonNode node, String field, String message) {
        String value = textValue(node, field);
        if (value == null || value.isBlank()) {
            throw invalid(message);
        }
        return value;
    }

    private String textValue(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.isTextual() ? value.textValue() : value.toString();
    }

    private BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel param override invalid: " + message);
    }

    private static class PathTarget {

        private final ObjectNode objectParent;
        private final ArrayNode arrayParent;
        private final String objectKey;
        private final int arrayIndex;
        private final String path;

        private PathTarget(ObjectNode objectParent, ArrayNode arrayParent, String objectKey, int arrayIndex,
                           String path) {
            this.objectParent = objectParent;
            this.arrayParent = arrayParent;
            this.objectKey = objectKey;
            this.arrayIndex = arrayIndex;
            this.path = path;
        }

        static PathTarget object(ObjectNode parent, String key, String path) {
            return new PathTarget(parent, null, key, -1, path);
        }

        static PathTarget array(ArrayNode parent, int index, String path) {
            return new PathTarget(null, parent, null, index, path);
        }

        String path() {
            return path;
        }

        JsonNode currentValue() {
            return objectParent == null ? arrayIndex < arrayParent.size() ? arrayParent.get(arrayIndex) : null : objectParent.get(objectKey);
        }

        /**
         * 数组只能替换已有元素或尾部追加。
         * 跳跃写入会被视为配置错误。
         */
        void set(JsonNode value) {
            if (objectParent != null) {
                objectParent.set(objectKey, value);
            } else if (arrayIndex < arrayParent.size()) {
                arrayParent.set(arrayIndex, value);
            } else if (arrayIndex == arrayParent.size()) {
                arrayParent.add(value);
            } else {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel param override invalid: array index is out of range");
            }
        }

        void remove() {
            if (objectParent != null) {
                objectParent.remove(objectKey);
            } else if (arrayIndex >= 0 && arrayIndex < arrayParent.size()) {
                arrayParent.remove(arrayIndex);
            }
        }
    }

    private static class PruneOptions {

        private final ObjectNode operationNode;
        private final boolean recursive;

        private PruneOptions(ObjectNode operationNode, boolean recursive) {
            this.operationNode = operationNode;
            this.recursive = recursive;
        }

        public ObjectNode operationNode() {
            return operationNode;
        }

        public boolean recursive() {
            return recursive;
        }
    }

    private static class SyncTarget {

        private final String kind;
        private final String key;

        private SyncTarget(String kind, String key) {
            this.kind = kind;
            this.key = key;
        }

        public String kind() {
            return kind;
        }

        public String key() {
            return key;
        }
    }
}
