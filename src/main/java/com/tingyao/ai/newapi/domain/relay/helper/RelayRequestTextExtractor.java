package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/** 按 Relay 协议提取原生请求中的可治理文本。 */
public class RelayRequestTextExtractor {

    /** 判断是否存在独立的非 Chat 文本字段规则。 */
    public boolean supports(String requestPath) {
        return "/v1/embeddings".equals(requestPath)
                || "/v1/rerank".equals(requestPath)
                || "/v1/moderations".equals(requestPath)
                || "/v1/responses".equals(requestPath)
                || "/v1/responses/compact".equals(requestPath);
    }

    /** 返回字段顺序与 Go 各请求的 GetTokenCountMeta 保持一致。 */
    public List<String> extract(JsonNode rootNode, String requestPath) {
        if (rootNode == null || !supports(requestPath)) {
            return List.of();
        }
        List<String> texts = new ArrayList<>();
        switch (requestPath) {
            case "/v1/embeddings", "/v1/moderations" -> addStringValues(rootNode.path("input"), texts);
            case "/v1/rerank" -> extractRerank(rootNode, texts);
            case "/v1/responses" -> extractResponses(rootNode, texts);
            case "/v1/responses/compact" -> extractCompact(rootNode, texts);
            default -> {
                // supports 已过滤未知路径。
            }
        }
        return List.copyOf(texts);
    }

    private void extractRerank(JsonNode rootNode, List<String> texts) {
        JsonNode documents = rootNode.path("documents");
        if (documents.isArray()) {
            for (JsonNode document : documents) {
                texts.add(document.isTextual() ? document.asText() : document.toString());
            }
        }
        addText(rootNode.path("query"), texts);
    }

    private void extractResponses(JsonNode rootNode, List<String> texts) {
        extractResponsesInput(rootNode.path("input"), texts);
        addRawField(rootNode, "instructions", texts);
        addRawField(rootNode, "metadata", texts);
        addRawField(rootNode, "text", texts);
        addRawField(rootNode, "tool_choice", texts);
        addRawField(rootNode, "prompt", texts);
        addRawField(rootNode, "tools", texts);
    }

    private void extractCompact(JsonNode rootNode, List<String> texts) {
        addRawField(rootNode, "instructions", texts);
        addRawField(rootNode, "input", texts);
    }

    private void extractResponsesInput(JsonNode inputNode, List<String> texts) {
        if (inputNode.isTextual()) {
            texts.add(inputNode.asText());
            return;
        }
        if (!inputNode.isArray()) {
            return;
        }
        for (JsonNode inputItem : inputNode) {
            JsonNode content = inputItem.path("content");
            if (content.isTextual()) {
                texts.add(content.asText());
                continue;
            }
            if (!content.isArray()) {
                continue;
            }
            for (JsonNode contentPart : content) {
                if ("input_text".equals(contentPart.path("type").asText())) {
                    addText(contentPart.path("text"), texts);
                }
            }
        }
    }

    private void addStringValues(JsonNode inputNode, List<String> texts) {
        if (inputNode.isTextual()) {
            texts.add(inputNode.asText());
            return;
        }
        if (!inputNode.isArray()) {
            return;
        }
        for (JsonNode item : inputNode) {
            addText(item, texts);
        }
    }

    private void addRawField(JsonNode rootNode, String fieldName, List<String> texts) {
        JsonNode value = rootNode.get(fieldName);
        if (value != null && !value.isNull()) {
            texts.add(value.toString());
        }
    }

    private void addText(JsonNode node, List<String> texts) {
        if (node != null && node.isTextual()) {
            texts.add(node.asText());
        }
    }
}
