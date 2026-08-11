package com.tingyao.ai.newapi.domain.relay.helper;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class RelayPromptTokenEstimator {

    /** 字符估算的换算比例。 */
    private static final int CHARS_PER_TOKEN = 4;
    /** 单条消息的格式开销。 */
    private static final int MESSAGE_OVERHEAD_TOKENS = 4;
    /** 单个工具的格式开销。 */
    private static final int TOOL_OVERHEAD_TOKENS = 8;
    /** 音频输入兜底额度。 */
    private static final int AUDIO_FALLBACK_TOKENS = 256;
    /** 视频输入兜底额度。 */
    private static final int VIDEO_FALLBACK_TOKENS = 8192;
    /** 普通文件兜底额度。 */
    private static final int FILE_FALLBACK_TOKENS = 4096;
    /** 非 OpenAI 图片兜底额度。 */
    private static final int NON_OPENAI_IMAGE_FALLBACK_TOKENS = 520;

    /** 非 Chat 协议原生文本提取器。 */
    private final RelayRequestTextExtractor relayRequestTextExtractor = new RelayRequestTextExtractor();

    public int estimate(RelayChatCompletionRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "messages is required");
        }

        int estimatedTokens = 0;
        if (request.getMessages() != null) {
            for (RelayChatMessage message : request.getMessages()) {
                estimatedTokens += estimateMessage(message, request.getModel());
            }
        }
        if (request.getPrompt() != null && !request.getPrompt().isNull()) {
            estimatedTokens += estimatePrompt(request.getPrompt());
        }
        estimatedTokens += estimateTools(request.getTools());
        if (estimatedTokens <= 0) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
        return estimatedTokens;
    }

    /** 非 Chat 协议直接按原生字段估算，避免依赖内部 Chat 消息形状。 */
    public int estimate(ValidatedRelayChatRequest validatedRequest) {
        if (validatedRequest == null) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_PARAMS);
        }
        if (!relayRequestTextExtractor.supports(validatedRequest.getRequestPath())) {
            return estimate(validatedRequest.getRequest());
        }
        String combinedText = String.join("\n", relayRequestTextExtractor.extract(
                validatedRequest.getRootNode(), validatedRequest.getRequestPath()));
        int estimatedTokens = estimateText(combinedText);
        if ("/v1/responses".equals(validatedRequest.getRequestPath())) {
            estimatedTokens += estimateResponsesMediaTokens(
                    validatedRequest.getRootNode(), validatedRequest.getRequest().getModel());
        }
        return estimatedTokens;
    }

    /** Completions 的字符串数组按各项文本累加，token ID 数组保留 JSON 长度兜底。 */
    private int estimatePrompt(JsonNode promptNode) {
        if (promptNode.isTextual()) {
            return estimateText(promptNode.asText());
        }
        if (promptNode.isArray()) {
            int estimatedTokens = 0;
            for (JsonNode promptItem : promptNode) {
                estimatedTokens += promptItem.isTextual()
                        ? estimateText(promptItem.asText())
                        : estimateText(promptItem.toString());
            }
            return Math.max(estimatedTokens, 1);
        }
        return estimateText(promptNode.toString());
    }

    private int estimateText(String text) {
        return Math.max(1, (lengthOf(text) + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN);
    }

    private int estimateMessage(RelayChatMessage message, String model) {
        if (message == null) {
            return MESSAGE_OVERHEAD_TOKENS;
        }
        int textLength = lengthOf(message.getRole())
                + lengthOf(message.getName())
                + lengthOf(message.getToolCallId())
                + lengthOf(message.getReasoningContent())
                + contentTextLength(message.getContent())
                + nodeLength(message.getToolCalls());
        int textTokens = Math.max(1, (textLength + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN);
        return MESSAGE_OVERHEAD_TOKENS + textTokens + estimateMediaTokens(message.getContent(), model);
    }

    /** 工具仅计入名称、描述、参数和固定格式开销。 */
    private int estimateTools(JsonNode toolsNode) {
        if (toolsNode == null || !toolsNode.isArray()) {
            return 0;
        }
        int estimatedTokens = 0;
        for (JsonNode toolNode : toolsNode) {
            JsonNode functionNode = toolNode.path("function");
            int textLength = lengthOf(functionNode.path("name").asText(null))
                    + lengthOf(functionNode.path("description").asText(null))
                    + nodeLength(functionNode.get("parameters"));
            estimatedTokens += TOOL_OVERHEAD_TOKENS + estimateOptionalTextLength(textLength);
        }
        return estimatedTokens;
    }

    /** 结构化消息只累加 text 内容，媒体由独立规则计量。 */
    private int contentTextLength(JsonNode contentNode) {
        if (contentNode == null || contentNode.isNull()) {
            return 0;
        }
        if (contentNode.isTextual()) {
            return contentNode.asText().length();
        }
        if (!contentNode.isArray()) {
            return 0;
        }
        int textLength = 0;
        for (JsonNode contentPart : contentNode) {
            if ("text".equals(contentPart.path("type").asText())) {
                textLength += lengthOf(contentPart.path("text").asText(null));
            }
        }
        return textLength;
    }

    /** 多媒体使用 Go 非流式计量未抓取文件时的兜底额度。 */
    private int estimateMediaTokens(JsonNode contentNode, String model) {
        if (contentNode == null || !contentNode.isArray()) {
            return 0;
        }
        int estimatedTokens = 0;
        for (JsonNode contentPart : contentNode) {
            String contentType = contentPart.path("type").asText();
            estimatedTokens += switch (contentType) {
                case "image_url" -> estimateImageTokens(contentPart.path("image_url"), model);
                case "input_audio" -> hasText(contentPart.path("input_audio"), "data")
                        ? AUDIO_FALLBACK_TOKENS : 0;
                case "video_url" -> hasText(contentPart.path("video_url"), "url")
                        ? VIDEO_FALLBACK_TOKENS : 0;
                case "file" -> hasText(contentPart.path("file"), "file_data")
                        ? FILE_FALLBACK_TOKENS : 0;
                default -> 0;
            };
        }
        return estimatedTokens;
    }

    /** Responses 媒体字段按 Go ParseInput 支持的 URL 形状计量。 */
    private int estimateResponsesMediaTokens(JsonNode rootNode, String model) {
        if (rootNode == null || !rootNode.path("input").isArray()) {
            return 0;
        }
        int estimatedTokens = 0;
        for (JsonNode inputItem : rootNode.path("input")) {
            JsonNode contentNode = inputItem.path("content");
            if (!contentNode.isArray()) {
                continue;
            }
            for (JsonNode contentPart : contentNode) {
                String contentType = contentPart.path("type").asText();
                if ("input_image".equals(contentType)) {
                    String imageUrl = resolveMediaUrl(contentPart.get("image_url"));
                    estimatedTokens += estimateImageTokens(imageUrl, null, model);
                } else if ("input_file".equals(contentType)
                        && resolveMediaUrl(contentPart.get("file_url")) != null) {
                    estimatedTokens += FILE_FALLBACK_TOKENS;
                }
            }
        }
        return estimatedTokens;
    }

    /** 图片兜底基数与 Go 的模型分类保持一致。 */
    private int estimateImageTokens(JsonNode imageNode, String model) {
        if (!hasText(imageNode, "url")) {
            return 0;
        }
        return estimateImageTokens(imageNode.path("url").asText(), imageNode.path("detail").asText(null), model);
    }

    private int estimateImageTokens(String imageUrl, String detail, String model) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return 0;
        }
        String normalizedModel = model == null ? "" : model.toLowerCase(Locale.ROOT);
        if (!isOpenAiTextModel(normalizedModel)) {
            return NON_OPENAI_IMAGE_FALLBACK_TOKENS;
        }
        int baseTokens = resolveOpenAiImageBaseTokens(normalizedModel);
        if ("low".equalsIgnoreCase(detail) && !isPatchBasedModel(normalizedModel)) {
            return baseTokens;
        }
        return baseTokens * 3;
    }

    private String resolveMediaUrl(JsonNode urlNode) {
        if (urlNode == null || urlNode.isNull()) {
            return null;
        }
        String url = urlNode.isTextual() ? urlNode.asText() : urlNode.path("url").asText(null);
        return url == null || url.isBlank() ? null : url;
    }

    private int resolveOpenAiImageBaseTokens(String model) {
        if (model.startsWith("gpt-4o-mini")) {
            return 2833;
        }
        if (model.startsWith("gpt-5-chat-latest")
                || (model.startsWith("gpt-5") && !model.contains("mini") && !model.contains("nano"))) {
            return 70;
        }
        if (model.startsWith("o1") || model.startsWith("o3")) {
            return 75;
        }
        if (model.contains("computer-use-preview")) {
            return 65;
        }
        return 85;
    }

    private boolean isPatchBasedModel(String model) {
        return model.contains("gpt-4.1-mini")
                || model.contains("gpt-4.1-nano")
                || model.startsWith("o4-mini")
                || model.startsWith("gpt-5-mini")
                || model.startsWith("gpt-5-nano");
    }

    private boolean isOpenAiTextModel(String model) {
        return model.contains("gpt-")
                || model.contains("o1")
                || model.contains("o3")
                || model.contains("o4")
                || model.contains("chatgpt");
    }

    private boolean hasText(JsonNode parentNode, String fieldName) {
        return parentNode != null
                && parentNode.isObject()
                && parentNode.hasNonNull(fieldName)
                && !parentNode.path(fieldName).asText().isBlank();
    }

    private int estimateOptionalTextLength(int textLength) {
        if (textLength <= 0) {
            return 0;
        }
        return (textLength + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN;
    }

    private int nodeLength(JsonNode jsonNode) {
        if (jsonNode == null || jsonNode.isNull()) {
            return 0;
        }
        if (jsonNode.isTextual()) {
            return jsonNode.asText().length();
        }
        return jsonNode.toString().length();
    }

    private int lengthOf(String value) {
        return value == null ? 0 : value.length();
    }
}
