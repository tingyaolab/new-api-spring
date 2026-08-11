package com.tingyao.ai.newapi.domain.channel.affinity;

import java.util.List;

/**
 * 亲和性单条规则，对齐 Go ChannelAffinityRule
 * 本期骨架未消费的字段仍保留，便于 Step 18.7 / 后续增量直接扩展
 */
public class ChannelAffinityRule {

    /** 规则名，用于 cache key 前缀与统计维度 */
    private String name;

    /** 模型正则集合，命中任一即视为通过 */
    private List<String> modelRegex;

    /** 请求路径正则集合，为空表示不限制 */
    private List<String> pathRegex;

    /** User-Agent 包含子串集合，空表示不限制 */
    private List<String> userAgentInclude;

    /** key 来源列表，按顺序尝试直到取到非空值 */
    private List<ChannelAffinityKeySource> keySources;

    /** 取到 key 值后的二次正则校验，为空跳过 */
    private String valueRegex;

    /** 单规则 TTL，<=0 时回退 default_ttl_seconds */
    private int ttlSeconds;

    /** 参数覆盖模板，本期骨架不消费，归 Step 18.7 */
    private Object paramOverrideTemplate;

    /** 命中亲和通道失败后是否跳过普通重试 */
    private boolean skipRetryOnFailure;

    /** cache key 是否包含 usingGroup 维度 */
    private boolean includeUsingGroup;

    /** cache key 是否包含 modelName 维度 */
    private boolean includeModelName;

    /** cache key 是否包含 ruleName 维度 */
    private boolean includeRuleName;

    public ChannelAffinityRule() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<String> getModelRegex() {
        return modelRegex;
    }

    public void setModelRegex(List<String> modelRegex) {
        this.modelRegex = modelRegex;
    }

    public List<String> getPathRegex() {
        return pathRegex;
    }

    public void setPathRegex(List<String> pathRegex) {
        this.pathRegex = pathRegex;
    }

    public List<String> getUserAgentInclude() {
        return userAgentInclude;
    }

    public void setUserAgentInclude(List<String> userAgentInclude) {
        this.userAgentInclude = userAgentInclude;
    }

    public List<ChannelAffinityKeySource> getKeySources() {
        return keySources;
    }

    public void setKeySources(List<ChannelAffinityKeySource> keySources) {
        this.keySources = keySources;
    }

    public String getValueRegex() {
        return valueRegex;
    }

    public void setValueRegex(String valueRegex) {
        this.valueRegex = valueRegex;
    }

    public int getTtlSeconds() {
        return ttlSeconds;
    }

    public void setTtlSeconds(int ttlSeconds) {
        this.ttlSeconds = ttlSeconds;
    }

    public Object getParamOverrideTemplate() {
        return paramOverrideTemplate;
    }

    public void setParamOverrideTemplate(Object paramOverrideTemplate) {
        this.paramOverrideTemplate = paramOverrideTemplate;
    }

    public boolean isSkipRetryOnFailure() {
        return skipRetryOnFailure;
    }

    public void setSkipRetryOnFailure(boolean skipRetryOnFailure) {
        this.skipRetryOnFailure = skipRetryOnFailure;
    }

    public boolean isIncludeUsingGroup() {
        return includeUsingGroup;
    }

    public void setIncludeUsingGroup(boolean includeUsingGroup) {
        this.includeUsingGroup = includeUsingGroup;
    }

    public boolean isIncludeModelName() {
        return includeModelName;
    }

    public void setIncludeModelName(boolean includeModelName) {
        this.includeModelName = includeModelName;
    }

    public boolean isIncludeRuleName() {
        return includeRuleName;
    }

    public void setIncludeRuleName(boolean includeRuleName) {
        this.includeRuleName = includeRuleName;
    }
}
