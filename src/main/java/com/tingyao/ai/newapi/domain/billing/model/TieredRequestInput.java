package com.tingyao.ai.newapi.domain.billing.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.nio.charset.StandardCharsets;

/** 阶梯表达式可读取的冻结请求上下文。 */
public class TieredRequestInput {

    private static final TieredRequestInput EMPTY = new TieredRequestInput(Map.of(), new byte[0]);

    /** 小写且去空白的请求头。 */
    private final Map<String, String> headers;
    /** 原始 JSON 请求体。 */
    private final byte[] body;
    /** 已解析的 JSON 请求体，避免磁盘缓存再次整体载入内存。 */
    private final JsonNode bodyNode;
    /** 已校验的 JSON 文本，主要用于音频请求。 */
    private final String bodyText;

    public TieredRequestInput(Map<String, String> headers, byte[] body) {
        this.headers = normalizeHeaders(headers);
        this.body = body == null ? new byte[0] : body.clone();
        this.bodyNode = null;
        this.bodyText = null;
    }

    public TieredRequestInput(Map<String, String> headers, JsonNode bodyNode) {
        this.headers = normalizeHeaders(headers);
        this.body = new byte[0];
        this.bodyNode = bodyNode;
        this.bodyText = null;
    }

    private TieredRequestInput(Map<String, String> headers, String bodyText) {
        this.headers = normalizeHeaders(headers);
        this.body = new byte[0];
        this.bodyNode = null;
        this.bodyText = bodyText;
    }

    public static TieredRequestInput fromJsonText(Map<String, String> headers, String bodyText) {
        return new TieredRequestInput(headers, bodyText);
    }

    public static TieredRequestInput empty() {
        return EMPTY;
    }

    public String getHeader(String name) {
        if (name == null) {
            return "";
        }
        return headers.getOrDefault(name.trim().toLowerCase(Locale.ROOT), "");
    }

    public byte[] getBody() {
        if (body.length > 0) {
            return body.clone();
        }
        if (bodyNode != null) {
            return bodyNode.toString().getBytes(StandardCharsets.UTF_8);
        }
        if (bodyText != null) {
            return bodyText.getBytes(StandardCharsets.UTF_8);
        }
        return new byte[0];
    }

    public JsonNode getBodyNode() {
        return bodyNode;
    }

    public String getBodyText() {
        return bodyText;
    }

    private Map<String, String> normalizeHeaders(Map<String, String> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : source.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().trim().toLowerCase(Locale.ROOT);
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            if (!key.isEmpty() && !value.isEmpty()) {
                normalized.put(key, value);
            }
        }
        return Map.copyOf(normalized);
    }
}
