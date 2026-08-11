package com.tingyao.ai.newapi.domain.relay.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.helper.RelayRequestTextExtractor;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class RelayPrecheckService {

    private static final Logger log = LoggerFactory.getLogger(RelayPrecheckService.class);

    private static final String OPTION_CHECK_SENSITIVE_ENABLED = "CheckSensitiveEnabled";
    private static final String OPTION_CHECK_SENSITIVE_ON_PROMPT_ENABLED = "CheckSensitiveOnPromptEnabled";
    private static final String OPTION_STOP_ON_SENSITIVE_ENABLED = "StopOnSensitiveEnabled";
    private static final String OPTION_SENSITIVE_WORDS = "SensitiveWords";

    private static final String DEFAULT_SENSITIVE_WORDS = "test_sensitive";

    private final OptionService optionService;
    /** 非 Chat 协议原生文本提取器。 */
    private final RelayRequestTextExtractor relayRequestTextExtractor = new RelayRequestTextExtractor();

    public RelayPrecheckService(OptionService optionService) {
        this.optionService = optionService;
    }

    public void checkBeforeRelay(TokenContext tokenContext, ValidatedRelayChatRequest validatedRequest) {
        if (!shouldCheckPromptSensitive()) {
            return;
        }

        List<String> sensitiveWords = loadSensitiveWords();
        if (sensitiveWords.isEmpty()) {
            return;
        }

        RelayChatCompletionRequest request = validatedRequest.getRequest();
        int hitCount = countRequestSensitiveHits(validatedRequest, request, sensitiveWords);
        if (hitCount <= 0) {
            return;
        }

        if (!isEnabled(OPTION_STOP_ON_SENSITIVE_ENABLED, true)) {
            return;
        }

        log.warn(
                "Relay request blocked by sensitive word precheck, userId={}, tokenId={}, model={}, hitCount={}",
                tokenContext.getUserId(),
                tokenContext.getTokenId(),
                request.getModel(),
                hitCount
        );
        throw new BusinessException(ErrorCode.FORBIDDEN, "Request contains sensitive words");
    }

    private int countRequestSensitiveHits(ValidatedRelayChatRequest validatedRequest,
                                           RelayChatCompletionRequest request,
                                           List<String> sensitiveWords) {
        if (relayRequestTextExtractor.supports(validatedRequest.getRequestPath())) {
            return countSensitiveTexts(relayRequestTextExtractor.extract(
                    validatedRequest.getRootNode(), validatedRequest.getRequestPath()), sensitiveWords);
        }
        return countSensitiveHits(request.getMessages(), sensitiveWords)
                + countPromptHits(request.getPrompt(), sensitiveWords);
    }

    private int countSensitiveTexts(List<String> texts, List<String> sensitiveWords) {
        int hitCount = 0;
        for (String text : texts) {
            hitCount += countTextHits(text, sensitiveWords);
        }
        return hitCount;
    }

    /** 生图提示词走与聊天提示词相同的敏感词开关。 */
    public void checkImagePrompt(TokenContext tokenContext, String model, String prompt) {
        if (!shouldCheckPromptSensitive()) {
            return;
        }
        int hitCount = countTextHits(prompt, loadSensitiveWords());
        if (hitCount <= 0 || !isEnabled(OPTION_STOP_ON_SENSITIVE_ENABLED, true)) {
            return;
        }
        log.warn(
                "Image relay request blocked by sensitive word precheck, userId={}, tokenId={}, model={}, hitCount={}",
                tokenContext.getUserId(), tokenContext.getTokenId(), model, hitCount
        );
        throw new BusinessException(ErrorCode.FORBIDDEN, "Request contains sensitive words");
    }

    private boolean shouldCheckPromptSensitive() {
        return isEnabled(OPTION_CHECK_SENSITIVE_ENABLED, true)
                && isEnabled(OPTION_CHECK_SENSITIVE_ON_PROMPT_ENABLED, true);
    }

    private boolean isEnabled(String optionKey, boolean defaultValue) {
        return optionService.getValue(optionKey)
                .map(value -> parseBoolean(value, defaultValue))
                .orElse(defaultValue);
    }

    private boolean parseBoolean(String value, boolean defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        String normalizedValue = value.trim().toLowerCase(Locale.ROOT);
        if ("true".equals(normalizedValue)) {
            return true;
        }
        if ("false".equals(normalizedValue)) {
            return false;
        }
        return defaultValue;
    }

    private List<String> loadSensitiveWords() {
        String rawWords = optionService.getValue(OPTION_SENSITIVE_WORDS).orElse(DEFAULT_SENSITIVE_WORDS);
        List<String> sensitiveWords = new ArrayList<>();
        String[] wordLines = rawWords.split("\\R");
        for (String wordLine : wordLines) {
            String normalizedWord = normalizeText(wordLine);
            if (!normalizedWord.isBlank()) {
                sensitiveWords.add(normalizedWord);
            }
        }
        return sensitiveWords;
    }

    private int countSensitiveHits(List<RelayChatMessage> messages, List<String> sensitiveWords) {
        if (messages == null || messages.isEmpty()) {
            return 0;
        }

        int hitCount = 0;
        for (RelayChatMessage message : messages) {
            hitCount += countMessageHits(message, sensitiveWords);
        }
        return hitCount;
    }

    private int countMessageHits(RelayChatMessage message, List<String> sensitiveWords) {
        JsonNode contentNode = message.getContent();
        if (contentNode == null || contentNode.isNull()) {
            return 0;
        }
        if (contentNode.isTextual()) {
            return countTextHits(contentNode.asText(), sensitiveWords);
        }
        if (!contentNode.isArray()) {
            return 0;
        }

        int hitCount = 0;
        for (JsonNode contentItem : contentNode) {
            hitCount += countContentItemHits(contentItem, sensitiveWords);
        }
        return hitCount;
    }

    private int countPromptHits(JsonNode promptNode, List<String> sensitiveWords) {
        if (promptNode == null || promptNode.isNull()) {
            return 0;
        }
        if (promptNode.isTextual()) {
            return countTextHits(promptNode.asText(), sensitiveWords);
        }
        if (!promptNode.isArray()) {
            return 0;
        }
        int hitCount = 0;
        for (JsonNode promptItem : promptNode) {
            if (promptItem.isTextual()) {
                hitCount += countTextHits(promptItem.asText(), sensitiveWords);
            }
        }
        return hitCount;
    }

    private int countContentItemHits(JsonNode contentItem, List<String> sensitiveWords) {
        if (contentItem == null || !contentItem.isObject()) {
            return 0;
        }
        JsonNode typeNode = contentItem.get("type");
        if (typeNode == null || !"text".equals(typeNode.asText())) {
            return 0;
        }
        JsonNode textNode = contentItem.get("text");
        if (textNode == null || !textNode.isTextual()) {
            return 0;
        }
        return countTextHits(textNode.asText(), sensitiveWords);
    }

    private int countTextHits(String text, List<String> sensitiveWords) {
        String normalizedText = normalizeText(text);
        if (normalizedText.isBlank()) {
            return 0;
        }

        int hitCount = 0;
        for (String sensitiveWord : sensitiveWords) {
            if (normalizedText.contains(sensitiveWord)) {
                hitCount++;
            }
        }
        return hitCount;
    }

    private String normalizeText(String text) {
        if (text == null) {
            return "";
        }
        return text.trim().toLowerCase(Locale.ROOT);
    }
}
