package com.tingyao.ai.newapi.domain.relay.protocol.gemini.usage;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.model.GeminiUsageMapping;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** 统一解析 Gemini usageMetadata，避免各协议入口产生计量语义漂移。 */
@Component
public class GeminiUsageMapper {

    private static final String GEMINI_USAGE_SEMANTIC = "gemini";

    public GeminiUsageMapping map(JsonNode usageMetadata, int fallbackPromptTokens) {
        int promptTokens = readInt(usageMetadata, "promptTokenCount")
                + readInt(usageMetadata, "toolUsePromptTokenCount");
        if (promptTokens <= 0) {
            promptTokens = Math.max(fallbackPromptTokens, 0);
        }

        int reasoningTokens = readInt(usageMetadata, "thoughtsTokenCount");
        int completionTokens = readInt(usageMetadata, "candidatesTokenCount") + reasoningTokens;
        int totalTokens = readInt(usageMetadata, "totalTokenCount");
        if (totalTokens > 0 && completionTokens <= 0) {
            // 对齐 Go：汇总总量存在时，用差值补齐上游漏报的输出 token。
            completionTokens = Math.max(totalTokens - promptTokens, 0);
        }
        if (totalTokens <= 0) {
            totalTokens = promptTokens + completionTokens;
        }

        ModalityTokens inputTokens = new ModalityTokens();
        appendModalityTokens(usageMetadata, "promptTokensDetails", inputTokens);
        appendModalityTokens(usageMetadata, "toolUsePromptTokensDetails", inputTokens);
        ModalityTokens outputTokens = new ModalityTokens();
        appendModalityTokens(usageMetadata, "candidatesTokensDetails", outputTokens);

        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(
                promptTokens,
                completionTokens,
                totalTokens,
                readInt(usageMetadata, "cachedContentTokenCount"),
                0,
                0,
                0,
                inputTokens.imageTokens,
                outputTokens.imageTokens,
                inputTokens.audioTokens,
                outputTokens.audioTokens,
                GEMINI_USAGE_SEMANTIC,
                null
        );
        return new GeminiUsageMapping(
                usageSnapshot, reasoningTokens, inputTokens.textTokens, outputTokens.textTokens);
    }

    public boolean hasUsageTokens(JsonNode usageMetadata) {
        if (usageMetadata == null || !usageMetadata.isObject()) {
            return false;
        }
        String[] summaryFields = {
                "promptTokenCount", "toolUsePromptTokenCount", "candidatesTokenCount",
                "totalTokenCount", "thoughtsTokenCount", "cachedContentTokenCount"
        };
        for (String summaryField : summaryFields) {
            if (readInt(usageMetadata, summaryField) != 0) {
                return true;
            }
        }
        // Gemini 可能只返回多模态明细，不能因此丢弃整个 usageMetadata。
        return hasDetailTokens(usageMetadata.path("promptTokensDetails"))
                || hasDetailTokens(usageMetadata.path("toolUsePromptTokensDetails"))
                || hasDetailTokens(usageMetadata.path("candidatesTokensDetails"));
    }

    private void appendModalityTokens(JsonNode usageMetadata,
                                      String detailField,
                                      ModalityTokens modalityTokens) {
        JsonNode details = usageMetadata == null ? null : usageMetadata.get(detailField);
        if (details == null || !details.isArray()) {
            return;
        }
        for (JsonNode detail : details) {
            int tokenCount = readInt(detail, "tokenCount");
            String modality = detail.path("modality").asText().toUpperCase(Locale.ROOT);
            switch (modality) {
                case "TEXT" -> modalityTokens.textTokens += tokenCount;
                case "IMAGE" -> modalityTokens.imageTokens += tokenCount;
                case "AUDIO" -> modalityTokens.audioTokens += tokenCount;
                default -> {
                    // 未知模态仍保留在汇总 token 中，不擅自归入已有计费类别。
                }
            }
        }
    }

    private boolean hasDetailTokens(JsonNode details) {
        if (!details.isArray()) {
            return false;
        }
        for (JsonNode detail : details) {
            if (readInt(detail, "tokenCount") != 0) {
                return true;
            }
        }
        return false;
    }

    private int readInt(JsonNode source, String fieldName) {
        if (source == null) {
            return 0;
        }
        JsonNode value = source.get(fieldName);
        return value != null && value.canConvertToInt() ? value.intValue() : 0;
    }

    private static final class ModalityTokens {

        private int textTokens;
        private int imageTokens;
        private int audioTokens;
    }
}
