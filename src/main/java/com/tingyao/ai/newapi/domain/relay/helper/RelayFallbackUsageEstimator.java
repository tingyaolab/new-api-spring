package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.helper.model.RelayOutputContentSnapshot;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** 上游缺失或漏报 usage 时，按响应文本补齐结算用量。 */
@Component
public class RelayFallbackUsageEstimator {

    private static final int GEMINI_IMAGE_FALLBACK_TOKENS = 1400;

    private final ObjectMapper objectMapper;
    private final RelayOutputTokenEstimator outputTokenEstimator;

    public RelayFallbackUsageEstimator(ObjectMapper objectMapper,
                                       RelayOutputTokenEstimator outputTokenEstimator) {
        this.objectMapper = objectMapper;
        this.outputTokenEstimator = outputTokenEstimator;
    }

    /** 非流式响应使用原始上游响应，避免协议转换丢失计量字段。 */
    public RelayUsageSnapshot resolveNonStream(String model,
                                               String responseBody,
                                               int estimatedPromptTokens,
                                               RelayUsageSnapshot upstreamUsage) {
        RelayOutputContentSnapshot outputContent = extractNonStreamOutput(responseBody);
        return resolveUsage(
                model,
                outputContent.getOutputText(),
                outputContent.getImageCount(),
                estimatedPromptTokens,
                upstreamUsage
        );
    }

    /** 流式响应使用已累计的增量文本，正常结束后统一补齐。 */
    public RelayUsageSnapshot resolveStream(String model,
                                            String outputText,
                                            int estimatedPromptTokens,
                                            RelayUsageSnapshot upstreamUsage) {
        return resolveUsage(model, outputText, 0, estimatedPromptTokens, upstreamUsage);
    }

    /** 只提取增量字段，避免结束事件中的完整响应与既有增量重复计量。 */
    public String extractStreamOutput(String sseLine) {
        String payload = extractSsePayload(sseLine);
        if (payload == null) {
            return "";
        }
        try {
            JsonNode rootNode = objectMapper.readTree(payload);
            StringBuilder outputText = new StringBuilder();
            appendOpenAiStreamOutput(rootNode, outputText);
            appendResponsesStreamOutput(rootNode, outputText);
            appendAnthropicStreamOutput(rootNode, outputText);
            appendGeminiOutput(rootNode, outputText);
            return outputText.toString();
        } catch (Exception exception) {
            return "";
        }
    }

    private RelayUsageSnapshot resolveUsage(String model,
                                            String outputText,
                                            int imageCount,
                                            int estimatedPromptTokens,
                                            RelayUsageSnapshot upstreamUsage) {
        // 上游值优先，只有缺失字段才使用本地估算。
        int fallbackPromptTokens = Math.max(estimatedPromptTokens, 0);
        int upstreamPromptTokens = upstreamUsage == null ? 0 : Math.max(upstreamUsage.getPromptTokens(), 0);
        int upstreamCompletionTokens = upstreamUsage == null ? 0 : Math.max(upstreamUsage.getCompletionTokens(), 0);
        int promptTokens = upstreamPromptTokens > 0 ? upstreamPromptTokens : fallbackPromptTokens;
        int completionTokens = upstreamCompletionTokens;
        if (completionTokens <= 0) {
            completionTokens = outputTokenEstimator.estimateByModel(model, outputText);
            if (completionTokens == 0 && imageCount > 0) {
                // 对齐 Go：纯图片输出缺少 usage 时，按每张 1400 token 防止零结算。
                completionTokens = saturatingImageTokens(imageCount);
            }
        }

        if (upstreamUsage != null
                && upstreamUsage.getTotalTokens() > 0
                && promptTokens == upstreamPromptTokens
                && completionTokens == upstreamCompletionTokens) {
            return upstreamUsage;
        }

        int totalTokens = resolveTotalTokens(
                upstreamUsage,
                upstreamPromptTokens,
                upstreamCompletionTokens,
                promptTokens,
                completionTokens
        );
        return copyUsage(upstreamUsage, promptTokens, completionTokens, totalTokens);
    }

    private int resolveTotalTokens(RelayUsageSnapshot upstreamUsage,
                                   int upstreamPromptTokens,
                                   int upstreamCompletionTokens,
                                   int promptTokens,
                                   int completionTokens) {
        // 用 long 合并后再饱和，避免异常大响应发生整数溢出。
        long totalTokens = upstreamUsage == null ? 0L : Math.max(upstreamUsage.getTotalTokens(), 0);
        if (upstreamPromptTokens == 0) {
            totalTokens += promptTokens;
        }
        if (upstreamCompletionTokens == 0) {
            totalTokens += completionTokens;
        }
        totalTokens = Math.max(totalTokens, (long) promptTokens + completionTokens);
        return totalTokens > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) totalTokens;
    }

    /** 保留缓存、多媒体和上游成本字段，仅替换缺失的文本 token。 */
    private RelayUsageSnapshot copyUsage(RelayUsageSnapshot upstreamUsage,
                                         int promptTokens,
                                         int completionTokens,
                                         int totalTokens) {
        if (upstreamUsage == null) {
            return new RelayUsageSnapshot(promptTokens, completionTokens, totalTokens);
        }
        return new RelayUsageSnapshot(
                promptTokens,
                completionTokens,
                totalTokens,
                upstreamUsage.getCachedTokens(),
                upstreamUsage.getCacheCreationTokens(),
                upstreamUsage.getCacheCreation5mTokens(),
                upstreamUsage.getCacheCreation1hTokens(),
                upstreamUsage.getImageTokens(),
                upstreamUsage.getOutputImageTokens(),
                upstreamUsage.getAudioTokens(),
                upstreamUsage.getCompletionAudioTokens(),
                upstreamUsage.getUsageSemantic(),
                upstreamUsage.getCost()
        );
    }

    private RelayOutputContentSnapshot extractNonStreamOutput(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return new RelayOutputContentSnapshot("", 0);
        }
        try {
            // 同一入口兼容各上游原生响应，不读取请求或元数据字段。
            JsonNode rootNode = objectMapper.readTree(responseBody);
            StringBuilder outputText = new StringBuilder();
            appendOpenAiNonStreamOutput(rootNode, outputText);
            appendResponsesNonStreamOutput(rootNode, outputText);
            appendAnthropicNonStreamOutput(rootNode, outputText);
            int imageCount = appendGeminiOutput(rootNode, outputText);
            return new RelayOutputContentSnapshot(outputText.toString(), imageCount);
        } catch (Exception exception) {
            return new RelayOutputContentSnapshot("", 0);
        }
    }

    private void appendOpenAiNonStreamOutput(JsonNode rootNode, StringBuilder outputText) {
        JsonNode choicesNode = rootNode.path("choices");
        if (!choicesNode.isArray()) {
            return;
        }
        // Chat、Completions 共享 choices，但输出字段位置不同。
        for (JsonNode choiceNode : choicesNode) {
            appendText(choiceNode.get("text"), outputText);
            JsonNode messageNode = choiceNode.path("message");
            appendContent(messageNode.get("content"), outputText);
            appendText(messageNode.get("reasoning_content"), outputText);
            appendText(messageNode.get("reasoning"), outputText);
            appendToolCalls(messageNode, outputText);
        }
    }

    private void appendOpenAiStreamOutput(JsonNode rootNode, StringBuilder outputText) {
        JsonNode choicesNode = rootNode.path("choices");
        if (!choicesNode.isArray()) {
            return;
        }
        for (JsonNode choiceNode : choicesNode) {
            appendText(choiceNode.get("text"), outputText);
            JsonNode deltaNode = choiceNode.path("delta");
            appendContent(deltaNode.get("content"), outputText);
            appendText(deltaNode.get("reasoning_content"), outputText);
            appendText(deltaNode.get("reasoning"), outputText);
            appendToolCalls(deltaNode, outputText);
        }
    }

    private void appendResponsesNonStreamOutput(JsonNode rootNode, StringBuilder outputText) {
        appendText(rootNode.get("output_text"), outputText);
        JsonNode outputNodeList = rootNode.path("output");
        if (!outputNodeList.isArray()) {
            return;
        }
        // Responses 的消息和函数调用均位于 output 数组。
        for (JsonNode outputNode : outputNodeList) {
            appendContent(outputNode.get("content"), outputText);
            appendText(outputNode.get("text"), outputText);
            appendText(outputNode.get("name"), outputText);
            appendText(outputNode.get("arguments"), outputText);
        }
    }

    private void appendResponsesStreamOutput(JsonNode rootNode, StringBuilder outputText) {
        String eventType = rootNode.path("type").asText("");
        if (eventType.endsWith(".delta")) {
            appendText(rootNode.get("delta"), outputText);
        }
    }

    private void appendAnthropicNonStreamOutput(JsonNode rootNode, StringBuilder outputText) {
        appendContent(rootNode.get("content"), outputText);
    }

    private void appendAnthropicStreamOutput(JsonNode rootNode, StringBuilder outputText) {
        if (!"content_block_delta".equals(rootNode.path("type").asText())) {
            return;
        }
        // 工具输入使用 partial_json，不能只统计可见文本。
        JsonNode deltaNode = rootNode.path("delta");
        appendText(deltaNode.get("text"), outputText);
        appendText(deltaNode.get("partial_json"), outputText);
    }

    private int appendGeminiOutput(JsonNode rootNode, StringBuilder outputText) {
        JsonNode candidatesNode = rootNode.path("candidates");
        if (!candidatesNode.isArray()) {
            return 0;
        }
        int imageCount = 0;
        // Gemini 的文本和图片都位于 candidate.content.parts。
        for (JsonNode candidateNode : candidatesNode) {
            JsonNode partsNode = candidateNode.path("content").path("parts");
            if (!partsNode.isArray()) {
                continue;
            }
            for (JsonNode partNode : partsNode) {
                appendText(partNode.get("text"), outputText);
                String mimeType = partNode.path("inlineData").path("mimeType").asText();
                if (mimeType.toLowerCase(Locale.ROOT).startsWith("image/")) {
                    imageCount++;
                }
            }
        }
        return imageCount;
    }

    private int saturatingImageTokens(int imageCount) {
        long imageTokens = (long) imageCount * GEMINI_IMAGE_FALLBACK_TOKENS;
        return imageTokens > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) imageTokens;
    }

    private void appendToolCalls(JsonNode messageNode, StringBuilder outputText) {
        JsonNode toolCallsNode = messageNode.path("tool_calls");
        if (toolCallsNode.isArray()) {
            for (JsonNode toolCallNode : toolCallsNode) {
                JsonNode functionNode = toolCallNode.path("function");
                appendText(functionNode.get("name"), outputText);
                appendText(functionNode.get("arguments"), outputText);
            }
        }
        // 兼容旧版 function_call，与 Go 的累积字段保持一致。
        JsonNode functionCallNode = messageNode.path("function_call");
        appendText(functionCallNode.get("name"), outputText);
        appendText(functionCallNode.get("arguments"), outputText);
    }

    private void appendContent(JsonNode contentNode, StringBuilder outputText) {
        if (contentNode == null || contentNode.isNull()) {
            return;
        }
        if (contentNode.isTextual()) {
            outputText.append(contentNode.asText());
            return;
        }
        if (contentNode.isArray()) {
            // 多段内容只读取文本节点，避免把图片或音频载荷计为文本。
            for (JsonNode partNode : contentNode) {
                appendText(partNode.get("text"), outputText);
                appendText(partNode.get("output_text"), outputText);
            }
        }
    }

    private void appendText(JsonNode textNode, StringBuilder outputText) {
        if (textNode != null && textNode.isTextual()) {
            outputText.append(textNode.asText());
        }
    }

    private String extractSsePayload(String sseLine) {
        if (sseLine == null) {
            return null;
        }
        // SSE 控制行和结束标记不包含可计量输出。
        String trimmedLine = sseLine.trim();
        if (!trimmedLine.startsWith("data:")) {
            return null;
        }
        String payload = trimmedLine.substring(5).trim();
        if (payload.isEmpty() || "[DONE]".equals(payload)) {
            return null;
        }
        return payload;
    }

}
