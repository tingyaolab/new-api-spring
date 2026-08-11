package com.tingyao.ai.newapi.domain.channel.affinity;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 亲和性主入口，对齐 Go service/channel_affinity.go 的最小子集
 * 骨架期只保留：规则匹配 + 本地缓存预选 + 成功后写入
 * 未实施能力：param_override_template 合并（归 Step 18.7）
 */
@Service
public class ChannelAffinityService {

    private static final Logger log = LoggerFactory.getLogger(ChannelAffinityService.class);

    /** 支持的 key 来源类型 */
    private static final String KEY_SOURCE_GJSON = "gjson";
    private static final String KEY_SOURCE_REQUEST_HEADER = "request_header";
    private static final String KEY_SOURCE_CONTEXT_INT = "context_int";
    private static final String KEY_SOURCE_CONTEXT_STRING = "context_string";
    private static final String USER_AGENT_HEADER = "User-Agent";

    private final ChannelAffinitySettingProvider settingProvider;
    private final ChannelAffinityCache affinityCache;

    /** 正则缓存，避免热路径重复编译 */
    private final ConcurrentHashMap<String, Pattern> regexCache = new ConcurrentHashMap<>();

    public ChannelAffinityService(ChannelAffinitySettingProvider settingProvider,
                                  ChannelAffinityCache affinityCache) {
        this.settingProvider = settingProvider;
        this.affinityCache = affinityCache;
    }

    /**
     * 分发前尝试匹配亲和性规则并返回预选结果
     * 未命中或亲和性关闭时返回 empty()
     */
    public ChannelAffinityPreselectResult preselect(String requestModel,
                                                    String requestPath,
                                                    String usingGroup,
                                                    JsonNode requestBody) {
        return preselect(requestModel, requestPath, usingGroup, requestBody, Map.of());
    }

    public ChannelAffinityPreselectResult preselect(String requestModel,
                                                    String requestPath,
                                                    String usingGroup,
                                                    JsonNode requestBody,
                                                    Map<String, String> requestHeaders) {
        return preselect(requestModel, requestPath, usingGroup, requestBody, requestHeaders, Map.of(), Map.of());
    }

    public ChannelAffinityPreselectResult preselect(String requestModel,
                                                    String requestPath,
                                                    String usingGroup,
                                                    JsonNode requestBody,
                                                    Map<String, String> requestHeaders,
                                                    Map<String, Integer> contextInts,
                                                    Map<String, String> contextStrings) {
        ChannelAffinitySetting setting = settingProvider.getSetting();
        if (setting == null || !setting.isEnabled()) {
            return ChannelAffinityPreselectResult.empty();
        }
        if (setting.getRules() == null || setting.getRules().isEmpty()) {
            return ChannelAffinityPreselectResult.empty();
        }

        for (ChannelAffinityRule rule : setting.getRules()) {
            if (!matchAnyRegex(rule.getModelRegex(), requestModel)) {
                continue;
            }
            if (rule.getPathRegex() != null && !rule.getPathRegex().isEmpty()
                    && !matchAnyRegex(rule.getPathRegex(), requestPath)) {
                continue;
            }
            if (rule.getUserAgentInclude() != null && !rule.getUserAgentInclude().isEmpty()
                    && !matchAnyIncludeIgnoreCase(rule.getUserAgentInclude(), findHeader(requestHeaders, USER_AGENT_HEADER))) {
                continue;
            }

            String affinityValue = extractAffinityValue(
                    rule.getKeySources(), requestBody, requestHeaders, contextInts, contextStrings);
            if (affinityValue == null || affinityValue.isEmpty()) {
                continue;
            }
            if (rule.getValueRegex() != null && !rule.getValueRegex().isEmpty()
                    && !matchAnyRegex(List.of(rule.getValueRegex()), affinityValue)) {
                continue;
            }

            int ttlSeconds = rule.getTtlSeconds() > 0 ? rule.getTtlSeconds() : setting.getDefaultTtlSeconds();
            String cacheKey = buildCacheKey(rule, requestModel, usingGroup, affinityValue);
            Integer preferredChannelId = affinityCache.get(cacheKey);
            return ChannelAffinityPreselectResult.of(
                    preferredChannelId,
                    cacheKey,
                    ttlSeconds,
                    rule.getName(),
                    usingGroup,
                    affinityFingerprint(affinityValue),
                    rule.isSkipRetryOnFailure(),
                    rule.getParamOverrideTemplate());
        }
        return ChannelAffinityPreselectResult.empty();
    }

    private boolean matchAnyIncludeIgnoreCase(List<String> patterns, String subject) {
        if (patterns == null || patterns.isEmpty() || subject == null || subject.isEmpty()) {
            return false;
        }
        String normalizedSubject = subject.toLowerCase(Locale.ROOT);
        for (String pattern : patterns) {
            if (pattern == null || pattern.isBlank()) {
                continue;
            }
            if (normalizedSubject.contains(pattern.trim().toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 请求成功后写入亲和性缓存
     * switch_on_success=true 写最终成功 channel；false 时回写首轮分发 channel
     */
    public void recordSuccess(ChannelAffinityPreselectResult preselect, int successChannelId) {
        if (preselect == null || !preselect.isMatched() || successChannelId <= 0) {
            return;
        }
        ChannelAffinitySetting setting = settingProvider.getSetting();
        if (setting == null || !setting.isEnabled()) {
            return;
        }
        int ttlSeconds = preselect.getTtlSeconds() > 0
                ? preselect.getTtlSeconds()
                : setting.getDefaultTtlSeconds();
        if (ttlSeconds <= 0) {
            ttlSeconds = 3600;
        }
        int channelIdToCache = resolveChannelIdToCache(setting, preselect, successChannelId);
        affinityCache.putWithTtl(preselect.getCacheKey(), channelIdToCache, ttlSeconds);
    }

    private int resolveChannelIdToCache(ChannelAffinitySetting setting,
                                        ChannelAffinityPreselectResult preselect,
                                        int successChannelId) {
        if (setting.isSwitchOnSuccess()) {
            return successChannelId;
        }
        Integer initialSelectedChannelId = preselect.getInitialSelectedChannelId();
        return initialSelectedChannelId != null && initialSelectedChannelId > 0
                ? initialSelectedChannelId
                : successChannelId;
    }

    /**
     * 亲和缓存命中但通道不可用时，按 keep_on_channel_disabled 决定是否清理当前 key
     * 对齐 Go middleware/distributor.go 中 preferred channel 不可用后的 ClearCurrentChannelAffinityCache
     */
    public void clearCurrentIfChannelUnavailable(ChannelAffinityPreselectResult preselect) {
        if (preselect == null || !preselect.isMatched() || !preselect.hasPreferredChannel()) {
            return;
        }
        ChannelAffinitySetting setting = settingProvider.getSetting();
        if (setting == null || !setting.isEnabled() || setting.isKeepOnChannelDisabled()) {
            return;
        }
        affinityCache.invalidate(preselect.getCacheKey());
    }

    // ==================== 内部方法 ====================

    /** 命中任一正则即返回 true；模式非法时忽略该模式 */
    private boolean matchAnyRegex(List<String> patterns, String subject) {
        if (patterns == null || patterns.isEmpty() || subject == null || subject.isEmpty()) {
            return false;
        }
        for (String pattern : patterns) {
            if (pattern == null || pattern.isEmpty()) {
                continue;
            }
            Pattern compiled = compilePattern(pattern);
            if (compiled != null && compiled.matcher(subject).find()) {
                return true;
            }
        }
        return false;
    }

    private Pattern compilePattern(String pattern) {
        Pattern cached = regexCache.get(pattern);
        if (cached != null) {
            return cached;
        }
        try {
            Pattern compiled = Pattern.compile(pattern);
            regexCache.putIfAbsent(pattern, compiled);
            return compiled;
        } catch (PatternSyntaxException e) {
            // 非法正则不阻塞主链，仅告警一次
            log.warn("Channel affinity regex compile failed, pattern={}, reason={}", pattern, e.getMessage());
            return null;
        }
    }

    /**
     * 按 key_sources 顺序尝试提取亲和值
     * 支持 gjson / request_header / context_int / context_string，context 来源由调用方按白名单构造
     */
    private String extractAffinityValue(List<ChannelAffinityKeySource> keySources,
                                        JsonNode requestBody,
                                        Map<String, String> requestHeaders,
                                        Map<String, Integer> contextInts,
                                        Map<String, String> contextStrings) {
        if (keySources == null || keySources.isEmpty()) {
            return null;
        }
        for (ChannelAffinityKeySource source : keySources) {
            if (source == null) {
                continue;
            }
            String value = extractAffinityValue(source, requestBody, requestHeaders, contextInts, contextStrings);
            if (value != null && !value.isEmpty()) {
                return value;
            }
        }
        return null;
    }

    private String extractAffinityValue(ChannelAffinityKeySource source,
                                        JsonNode requestBody,
                                        Map<String, String> requestHeaders,
                                        Map<String, Integer> contextInts,
                                        Map<String, String> contextStrings) {
        if (KEY_SOURCE_CONTEXT_INT.equalsIgnoreCase(source.getType())) {
            return readContextInt(contextInts, source.getKey());
        }
        if (KEY_SOURCE_CONTEXT_STRING.equalsIgnoreCase(source.getType())) {
            return readContextString(contextStrings, source.getKey());
        }
        if (KEY_SOURCE_REQUEST_HEADER.equalsIgnoreCase(source.getType())) {
            return findHeader(requestHeaders, source.getKey());
        }
        if (!KEY_SOURCE_GJSON.equalsIgnoreCase(source.getType())) {
            return null;
        }
        String path = source.getPath();
        if (path == null || path.isEmpty() || requestBody == null || requestBody.isMissingNode()) {
            return null;
        }
        return readJsonNodeByDotPath(requestBody, path);
    }

    private String readContextInt(Map<String, Integer> contextInts, String key) {
        if (contextInts == null || contextInts.isEmpty() || key == null || key.isBlank()) {
            return null;
        }
        Integer value = contextInts.get(key);
        if (value == null || value <= 0) {
            return null;
        }
        return Integer.toString(value);
    }

    private String readContextString(Map<String, String> contextStrings, String key) {
        if (contextStrings == null || contextStrings.isEmpty() || key == null || key.isBlank()) {
            return null;
        }
        String value = contextStrings.get(key);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String findHeader(Map<String, String> requestHeaders, String headerName) {
        if (requestHeaders == null || requestHeaders.isEmpty() || headerName == null || headerName.isBlank()) {
            return null;
        }
        String directValue = requestHeaders.get(headerName);
        if (directValue != null) {
            return directValue.trim();
        }
        for (Map.Entry<String, String> entry : requestHeaders.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(headerName)) {
                return entry.getValue() == null ? null : entry.getValue().trim();
            }
        }
        return null;
    }

    /**
     * 支持 gjson 风格 dot 路径，例如 "metadata.user_id" 或 "prompt_cache_key"
     * 内部转换为 Jackson JsonPointer 形式，不支持数组下标（骨架期不需要）
     */
    private String readJsonNodeByDotPath(JsonNode root, String dotPath) {
        String pointerExpression = "/" + dotPath.replace('.', '/');
        JsonNode node = root.at(pointerExpression);
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        if (node.isTextual() || node.isNumber() || node.isBoolean()) {
            return node.asText().trim();
        }
        return node.toString().trim();
    }

    /** 构造 cache key，严格对齐 Go buildChannelAffinityCacheKeySuffix + namespace */
    private String buildCacheKey(ChannelAffinityRule rule,
                                 String modelName,
                                 String usingGroup,
                                 String affinityValue) {
        StringBuilder builder = new StringBuilder(ChannelAffinityCache.NAMESPACE).append(':');
        boolean appended = false;
        if (rule.isIncludeRuleName() && rule.getName() != null && !rule.getName().isEmpty()) {
            builder.append(rule.getName());
            appended = true;
        }
        if (rule.isIncludeModelName() && modelName != null && !modelName.isEmpty()) {
            if (appended) {
                builder.append(':');
            }
            builder.append(modelName);
            appended = true;
        }
        if (rule.isIncludeUsingGroup() && usingGroup != null && !usingGroup.isEmpty()) {
            if (appended) {
                builder.append(':');
            }
            builder.append(usingGroup);
            appended = true;
        }
        if (appended) {
            builder.append(':');
        }
        builder.append(affinityValue);
        return builder.toString();
    }

    private String affinityFingerprint(String affinityValue) {
        if (affinityValue == null || affinityValue.isBlank()) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] bytes = digest.digest(affinityValue.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte value : bytes) {
                builder.append(String.format("%02x", value));
            }
            return builder.length() >= 8 ? builder.substring(0, 8) : builder.toString();
        } catch (NoSuchAlgorithmException exception) {
            return "";
        }
    }
}
