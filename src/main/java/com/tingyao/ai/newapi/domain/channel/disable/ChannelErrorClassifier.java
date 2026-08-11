package com.tingyao.ai.newapi.domain.channel.disable;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.StatusCodeRangeOptionKeys;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 渠道错误分类器
 * 对齐 Go service/channel.go ShouldDisableChannel 判定链：
 *   AutomaticDisableChannelEnabled -> IsChannelError -> IsSkipRetryError
 *   -> ShouldDisableByStatusCode -> AutomaticDisableKeywords 关键字命中
 */
@Component
public class ChannelErrorClassifier {

    /** Go 端约定：errorCode 前缀为 "channel:" 视为渠道级错误 */
    private static final String CHANNEL_ERROR_PREFIX = "channel:";

    private final OptionService optionService;

    public ChannelErrorClassifier(OptionService optionService) {
        this.optionService = optionService;
    }

    public boolean isAutomaticDisableEnabled() {
        return optionService.getValue("AutomaticDisableChannelEnabled")
                .map(Boolean::parseBoolean)
                .orElse(Boolean.FALSE);
    }

    public boolean isChannelError(String upstreamErrorType) {
        if (upstreamErrorType == null) {
            return false;
        }
        return upstreamErrorType.startsWith(CHANNEL_ERROR_PREFIX);
    }

    public boolean shouldDisableByStatusCode(Integer statusCode) {
        if (statusCode == null) {
            return false;
        }
        List<StatusCodeRangeParser.StatusCodeRange> ranges = StatusCodeRangeParser.parse(
                optionService.getValue(StatusCodeRangeOptionKeys.AUTOMATIC_DISABLE_STATUS_CODES).orElse(""));
        if (ranges.isEmpty()) {
            return false;
        }
        return StatusCodeRangeParser.matches(ranges, statusCode);
    }

    /**
     * 关键字命中判定
     * Go 端用 AC 自动机，Spring 侧关键字量小，直接 lower + contains 循环即可，避免引入新依赖
     */
    public boolean matchesDisableKeywords(String errorMessage) {
        if (errorMessage == null || errorMessage.isEmpty()) {
            return false;
        }
        List<String> keywords = loadDisableKeywords();
        if (keywords.isEmpty()) {
            return false;
        }
        String lowerMessage = errorMessage.toLowerCase(Locale.ROOT);
        for (String keyword : keywords) {
            if (lowerMessage.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 组合判定：是否应触发自动禁用
     * 严格按 Go ShouldDisableChannel 顺序
     */
    public boolean shouldDisable(ChannelDisableContext context) {
        if (!isAutomaticDisableEnabled()) {
            return false;
        }
        if (context == null) {
            return false;
        }
        if (!context.isAutoBan()) {
            return false;
        }
        if (isChannelError(context.getUpstreamErrorType())) {
            return true;
        }
        if (context.isSkipRetry()) {
            return false;
        }
        if (shouldDisableByStatusCode(context.getUpstreamStatusCode())) {
            return true;
        }
        return matchesDisableKeywords(context.getErrorMessage());
    }

    private List<String> loadDisableKeywords() {
        String raw = optionService.getValue("AutomaticDisableKeywords").orElse("");
        if (raw.isBlank()) {
            return List.of();
        }
        // 换行分隔（对齐 Go 端配置风格），归一化小写
        List<String> keywords = new ArrayList<>();
        for (String rawKeyword : raw.split("\\R")) {
            String trimmed = rawKeyword.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty()) {
                keywords.add(trimmed);
            }
        }
        return keywords;
    }
}
