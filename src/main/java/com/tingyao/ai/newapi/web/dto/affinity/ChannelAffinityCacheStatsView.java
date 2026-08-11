package com.tingyao.ai.newapi.web.dto.affinity;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

/**
 * 亲和缓存统计视图
 */
public class ChannelAffinityCacheStatsView {

    private final boolean enabled;
    private final int total;
    private final int unknown;

    @JsonProperty("by_rule_name")
    private final Map<String, Integer> byRuleName;

    @JsonProperty("cache_capacity")
    private final int cacheCapacity;

    @JsonProperty("cache_algo")
    private final String cacheAlgo;

    public ChannelAffinityCacheStatsView(boolean enabled,
                                         int total,
                                         int unknown,
                                         Map<String, Integer> byRuleName,
                                         int cacheCapacity,
                                         String cacheAlgo) {
        this.enabled = enabled;
        this.total = total;
        this.unknown = unknown;
        this.byRuleName = byRuleName;
        this.cacheCapacity = cacheCapacity;
        this.cacheAlgo = cacheAlgo;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getTotal() {
        return total;
    }

    public int getUnknown() {
        return unknown;
    }

    public Map<String, Integer> getByRuleName() {
        return byRuleName;
    }

    public int getCacheCapacity() {
        return cacheCapacity;
    }

    public String getCacheAlgo() {
        return cacheAlgo;
    }
}
