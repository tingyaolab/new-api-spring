package com.tingyao.ai.newapi.domain.relay.override;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 按 Go 默认安全边界记录会影响请求语义的参数覆盖操作。 */
class ParamOverrideAuditRecorder {

    /** 非 Debug 模式只记录会改变模型或主要输入语义的路径。 */
    private static final List<String> AUDITED_PATH_PREFIXES = List.of(
            "model", "original_model", "upstream_model", "service_tier", "inference_geo", "speed",
            "messages", "input", "instructions", "system", "contents", "systemInstruction", "system_instruction"
    );

    private final Set<String> lines = new LinkedHashSet<>();

    /** 与 Go 一致，记录前先判断 path、from、to 任一端是否需要审计。 */
    void record(String mode, String path, String from, String to, JsonNode value) {
        String normalizedMode = normalize(mode);
        String normalizedPath = normalize(path);
        String normalizedFrom = normalize(from);
        String normalizedTo = normalize(to);
        if (!shouldAudit(normalizedPath) && !shouldAudit(normalizedFrom) && !shouldAudit(normalizedTo)) {
            return;
        }
        String line = buildLine(normalizedMode, normalizedPath, normalizedFrom, normalizedTo, value);
        if (!line.isBlank()) {
            lines.add(line);
        }
    }

    List<String> lines() {
        // LinkedHashSet 同时保证去重和配置执行顺序。
        return List.copyOf(new ArrayList<>(lines));
    }

    private boolean shouldAudit(String path) {
        if (path.isBlank()) {
            return false;
        }
        for (String prefix : AUDITED_PATH_PREFIXES) {
            if (path.equals(prefix) || path.startsWith(prefix + ".")) {
                return true;
            }
        }
        return false;
    }

    private String buildLine(String mode, String path, String from, String to, JsonNode value) {
        // 文本格式由 default 前端按首个空格拆分操作名和详情。
        return switch (mode) {
            case "set" -> path.isBlank() ? "" : "set " + path + " = " + formatValue(value);
            case "delete" -> path.isBlank() ? "" : "delete " + path;
            case "copy", "move" -> from.isBlank() || to.isBlank() ? "" : mode + " " + from + " -> " + to;
            case "prepend", "append" -> path.isBlank() ? "" : mode + " " + path + " with " + formatValue(value);
            case "trim_prefix", "trim_suffix", "ensure_prefix", "ensure_suffix" ->
                    path.isBlank() ? "" : mode + " " + path + " with " + formatValue(value);
            case "trim_space", "to_lower", "to_upper" -> path.isBlank() ? "" : mode + " " + path;
            case "replace", "regex_replace" ->
                    path.isBlank() ? "" : mode + " " + path + " from " + from + " to " + to;
            case "return_error" -> "return_error " + formatValue(value);
            default -> path.isBlank() ? mode : mode + " " + path;
        };
    }

    private String formatValue(JsonNode value) {
        if (value == null || value.isNull()) {
            return "<empty>";
        }
        return value.isTextual() ? value.textValue() : value.toString();
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
