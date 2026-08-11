package com.tingyao.ai.newapi.domain.channel.affinity.observation;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityCache;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityRule;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinitySetting;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinitySettingProvider;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.web.dto.affinity.ChannelAffinityCacheStatsView;
import com.tingyao.ai.newapi.web.dto.affinity.ChannelAffinityUsageCacheStatsView;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ChannelAffinityObservationService {

    private final ChannelAffinitySettingProvider settingProvider;
    private final ChannelAffinityCache affinityCache;
    private final ConcurrentHashMap<String, UsageCounters> usageCounters = new ConcurrentHashMap<>();

    public ChannelAffinityObservationService(ChannelAffinitySettingProvider settingProvider,
                                             ChannelAffinityCache affinityCache) {
        this.settingProvider = settingProvider;
        this.affinityCache = affinityCache;
    }

    public ChannelAffinityCacheStatsView getCacheStats() {
        ChannelAffinitySetting setting = settingProvider.getSetting();
        if (setting == null) {
            return new ChannelAffinityCacheStatsView(false, 0, 0, Map.of(), 0, "");
        }
        // Go 只统计 include_rule_name=true 的规则
        Map<String, ChannelAffinityRule> ruleByName = loadCountableRules(setting);
        Map<String, Integer> byRuleName = initializeRuleCounts(ruleByName);
        List<String> keys = affinityCache.keysSnapshot();
        int unknown = countKeys(keys, ruleByName, byRuleName);
        return new ChannelAffinityCacheStatsView(
                setting.isEnabled(),
                keys.size(),
                unknown,
                byRuleName,
                affinityCache.capacity(),
                affinityCache.algorithm());
    }

    public int clearAllCache() {
        return affinityCache.invalidateAllEntries();
    }

    public int clearCacheByRuleName(String ruleName) {
        String normalizedRuleName = normalizeRequiredRuleName(ruleName);
        ChannelAffinitySetting setting = settingProvider.getSetting();
        if (setting == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "channel_affinity_setting 未初始化");
        }
        ChannelAffinityRule matchedRule = findRule(setting, normalizedRuleName);
        if (matchedRule == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "未知规则名称");
        }
        // 没有规则名前缀的 key 无法安全批量删除
        if (!matchedRule.isIncludeRuleName()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "该规则未启用 include_rule_name，无法按规则清空缓存");
        }
        return affinityCache.invalidateByRuleNamePrefix(normalizedRuleName);
    }

    public ChannelAffinityUsageCacheStatsView getUsageCacheStats(String ruleName, String usingGroup, String keyFp) {
        String normalizedRuleName = trim(ruleName);
        String normalizedUsingGroup = trim(usingGroup);
        String normalizedKeyFp = trim(keyFp);
        UsageCounters counters = usageCounters.get(entryKey(normalizedRuleName, normalizedUsingGroup, normalizedKeyFp));
        if (counters == null) {
            return new ChannelAffinityUsageCacheStatsView(normalizedRuleName, normalizedUsingGroup, normalizedKeyFp);
        }
        return counters.toView(normalizedRuleName, normalizedUsingGroup, normalizedKeyFp);
    }

    public void observeUsage(ChannelAffinityPreselectResult preselect, RelayUsageSnapshot usageSnapshot) {
        if (preselect == null || !preselect.isMatched() || usageSnapshot == null || preselect.getTtlSeconds() <= 0) {
            return;
        }
        String key = entryKey(preselect.getRuleName(), preselect.getUsingGroup(), preselect.getKeyFingerprint());
        if (key.isEmpty()) {
            return;
        }
        usageCounters.compute(key, (ignored, current) -> {
            UsageCounters counters = current == null ? new UsageCounters() : current;
            counters.add(preselect.getTtlSeconds(), usageSnapshot);
            return counters;
        });
    }

    private Map<String, ChannelAffinityRule> loadCountableRules(ChannelAffinitySetting setting) {
        Map<String, ChannelAffinityRule> ruleByName = new LinkedHashMap<>();
        for (ChannelAffinityRule rule : setting.getRules()) {
            String name = trim(rule.getName());
            if (name.isEmpty() || !rule.isIncludeRuleName()) {
                continue;
            }
            ruleByName.put(name, rule);
        }
        return ruleByName;
    }

    private Map<String, Integer> initializeRuleCounts(Map<String, ChannelAffinityRule> ruleByName) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String ruleName : ruleByName.keySet()) {
            counts.put(ruleName, 0);
        }
        return counts;
    }

    private int countKeys(List<String> keys,
                          Map<String, ChannelAffinityRule> ruleByName,
                          Map<String, Integer> byRuleName) {
        int unknown = 0;
        for (String key : keys) {
            // key 格式异常统一归入 unknown
            String[] parts = splitNamespacedKey(key);
            if (parts.length < 2) {
                unknown++;
                continue;
            }
            ChannelAffinityRule rule = ruleByName.get(parts[0]);
            if (rule == null || isMalformedKey(parts, rule)) {
                unknown++;
                continue;
            }
            byRuleName.put(parts[0], byRuleName.getOrDefault(parts[0], 0) + 1);
        }
        return unknown;
    }

    private String[] splitNamespacedKey(String key) {
        String prefix = ChannelAffinityCache.NAMESPACE + ":";
        if (key == null || !key.startsWith(prefix)) {
            return new String[0];
        }
        // 去掉 namespace 后第一段应为 ruleName
        return key.substring(prefix.length()).split(":");
    }

    private boolean isMalformedKey(String[] parts, ChannelAffinityRule rule) {
        if (rule.isIncludeModelName() && parts.length < 3) {
            return true;
        }
        if (rule.isIncludeUsingGroup()) {
            // include_model_name 会额外占用一段 key
            int minParts = rule.isIncludeModelName() ? 4 : 3;
            return parts.length < minParts;
        }
        return false;
    }

    private ChannelAffinityRule findRule(ChannelAffinitySetting setting, String ruleName) {
        for (ChannelAffinityRule rule : setting.getRules()) {
            if (ruleName.equals(trim(rule.getName()))) {
                return rule;
            }
        }
        return null;
    }

    private String normalizeRequiredRuleName(String ruleName) {
        String normalized = trim(ruleName);
        if (normalized.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "rule_name 不能为空");
        }
        return normalized;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private String entryKey(String ruleName, String usingGroup, String keyFp) {
        String normalizedRuleName = trim(ruleName);
        String normalizedKeyFp = trim(keyFp);
        if (normalizedRuleName.isEmpty() || normalizedKeyFp.isEmpty()) {
            return "";
        }
        return normalizedRuleName + "\n" + trim(usingGroup) + "\n" + normalizedKeyFp;
    }

    private static class UsageCounters {

        private long hit;
        private long total;
        private long windowSeconds;
        private long promptTokens;
        private long completionTokens;
        private long totalTokens;
        private long cachedTokens;
        private long lastSeenAt;

        private void add(long ttlSeconds, RelayUsageSnapshot usageSnapshot) {
            total++;
            long cached = Math.max(0, usageSnapshot.getCachedTokens());
            if (cached > 0) {
                hit++;
            }
            windowSeconds = ttlSeconds;
            lastSeenAt = Instant.now().getEpochSecond();
            promptTokens += Math.max(0, usageSnapshot.getPromptTokens());
            completionTokens += Math.max(0, usageSnapshot.getCompletionTokens());
            totalTokens += Math.max(0, usageSnapshot.getTotalTokens());
            cachedTokens += cached;
        }

        private ChannelAffinityUsageCacheStatsView toView(String ruleName, String usingGroup, String keyFp) {
            return new ChannelAffinityUsageCacheStatsView(
                    ruleName,
                    usingGroup,
                    keyFp,
                    "",
                    hit,
                    total,
                    windowSeconds,
                    promptTokens,
                    completionTokens,
                    totalTokens,
                    cachedTokens,
                    0L,
                    lastSeenAt);
        }
    }
}
