package com.tingyao.ai.newapi.domain.channel.affinity;

import java.util.ArrayList;
import java.util.List;

/**
 * 亲和性总设置，对齐 Go ChannelAffinitySetting
 * Provider 默认注入 Go codex / claude cli trace 规则，POJO 自身保持空规则便于覆盖
 */
public class ChannelAffinitySetting {

    /** 亲和性总开关 */
    private boolean enabled = true;
    private String cacheBackend = "local"; // local or redis

    /** 是否用最终成功 channel 覆盖首轮分发 channel */
    private boolean switchOnSuccess = true;

    /** 通道禁用时是否保留当前 key 缓存 */
    private boolean keepOnChannelDisabled = false;

    /** 本地缓存最大容量，<=0 时回退 100000 */
    private int maxEntries = 100_000;

    /** 默认 TTL 秒，<=0 时回退 3600 */
    private int defaultTtlSeconds = 3600;

    /** 规则集合，为空时亲和性直接跳过 */
    private List<ChannelAffinityRule> rules = new ArrayList<>();

    public ChannelAffinitySetting() {
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getCacheBackend() {
        return cacheBackend;
    }

    public void setCacheBackend(String cacheBackend) {
        this.cacheBackend = cacheBackend == null || cacheBackend.isBlank() ? "local" : cacheBackend.trim();
    }

    public boolean isSwitchOnSuccess() {
        return switchOnSuccess;
    }

    public void setSwitchOnSuccess(boolean switchOnSuccess) {
        this.switchOnSuccess = switchOnSuccess;
    }

    public boolean isKeepOnChannelDisabled() {
        return keepOnChannelDisabled;
    }

    public void setKeepOnChannelDisabled(boolean keepOnChannelDisabled) {
        this.keepOnChannelDisabled = keepOnChannelDisabled;
    }

    public int getMaxEntries() {
        return maxEntries;
    }

    public void setMaxEntries(int maxEntries) {
        this.maxEntries = maxEntries;
    }

    public int getDefaultTtlSeconds() {
        return defaultTtlSeconds;
    }

    public void setDefaultTtlSeconds(int defaultTtlSeconds) {
        this.defaultTtlSeconds = defaultTtlSeconds;
    }

    public List<ChannelAffinityRule> getRules() {
        return rules;
    }

    public void setRules(List<ChannelAffinityRule> rules) {
        this.rules = rules == null ? new ArrayList<>() : rules;
    }
}
