package com.tingyao.ai.newapi.domain.channel.affinity.observation;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityCache;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityRule;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinitySettingProvider;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.web.dto.affinity.ChannelAffinityCacheStatsView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChannelAffinityObservationServiceTest {

    private ChannelAffinitySettingProvider settingProvider;
    private ChannelAffinityCache affinityCache;
    private ChannelAffinityObservationService observationService;

    @BeforeEach
    void setUp() {
        settingProvider = new ChannelAffinitySettingProvider();
        settingProvider.getSetting().setRules(List.of(rule("rule-a", true), rule("rule-b", false)));
        affinityCache = new ChannelAffinityCache(settingProvider);
        observationService = new ChannelAffinityObservationService(settingProvider, affinityCache);
    }

    @Test
    void getCacheStatsCountsKnownRuleAndUnknownEntries() {
        affinityCache.putWithTtl(ChannelAffinityCache.NAMESPACE + ":rule-a:gpt-4o:tenant-1", 10, 3600);
        affinityCache.putWithTtl(ChannelAffinityCache.NAMESPACE + ":rule-b:tenant-2", 11, 3600);

        // 只有 include_rule_name=true 的规则可被 Go 统计归类
        ChannelAffinityCacheStatsView stats = observationService.getCacheStats();

        assertThat(stats.isEnabled()).isTrue();
        assertThat(stats.getTotal()).isEqualTo(2);
        assertThat(stats.getUnknown()).isEqualTo(1);
        assertThat(stats.getByRuleName()).containsEntry("rule-a", 1);
        assertThat(stats.getCacheAlgo()).isEqualTo("LRU");
    }

    @Test
    void clearCacheByRuleNameDeletesOnlyMatchedRule() {
        affinityCache.putWithTtl(ChannelAffinityCache.NAMESPACE + ":rule-a:gpt-4o:tenant-1", 10, 3600);
        affinityCache.putWithTtl(ChannelAffinityCache.NAMESPACE + ":rule-a2:gpt-4o:tenant-2", 12, 3600);

        // 规则名前缀相似时不能误删 rule-a2
        int deleted = observationService.clearCacheByRuleName("rule-a");

        assertThat(deleted).isEqualTo(1);
        assertThat(affinityCache.keysSnapshot()).containsExactly(ChannelAffinityCache.NAMESPACE + ":rule-a2:gpt-4o:tenant-2");
    }

    @Test
    void clearCacheByRuleNameRejectsUnknownRule() {
        assertThatThrownBy(() -> observationService.clearCacheByRuleName("missing"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("未知规则名称");
    }

    @Test
    void getUsageCacheStatsReturnsEmptyCountersForMissingEntry() {
        var stats = observationService.getUsageCacheStats("rule-a", "default", "fp-1");

        assertThat(stats.getRuleName()).isEqualTo("rule-a");
        assertThat(stats.getUsingGroup()).isEqualTo("default");
        assertThat(stats.getKeyFingerprint()).isEqualTo("fp-1");
        assertThat(stats.getTotal()).isZero();
    }

    @Test
    void observeUsageAccumulatesCountersByRuleGroupAndFingerprint() {
        ChannelAffinityPreselectResult preselect = ChannelAffinityPreselectResult.of(
                10,
                ChannelAffinityCache.NAMESPACE + ":rule-a:gpt-4o:tenant-1",
                3600,
                "rule-a",
                "default",
                "fp-1");

        // cached_tokens 大于 0 时计为一次 hit
        observationService.observeUsage(preselect, new RelayUsageSnapshot(100, 20, 120, 30, 0, 0, 0, 0, 0, null));
        var stats = observationService.getUsageCacheStats("rule-a", "default", "fp-1");

        assertThat(stats.getHit()).isEqualTo(1L);
        assertThat(stats.getTotal()).isEqualTo(1L);
        assertThat(stats.getPromptTokens()).isEqualTo(100L);
        assertThat(stats.getCachedTokens()).isEqualTo(30L);
        assertThat(stats.getWindowSeconds()).isEqualTo(3600L);
    }

    private ChannelAffinityRule rule(String name, boolean includeRuleName) {
        ChannelAffinityRule rule = new ChannelAffinityRule();
        rule.setName(name);
        rule.setIncludeRuleName(includeRuleName);
        rule.setIncludeModelName(true);
        return rule;
    }
}
