package com.tingyao.ai.newapi.domain.billing.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.Map;

/** 对外公开的五类倍率快照。 */
public class RatioExportSnapshot {

    /** 模型输入倍率。 */
    @JsonProperty("model_ratio")
    private final Map<String, BigDecimal> modelRatio;
    /** 模型输出倍率。 */
    @JsonProperty("completion_ratio")
    private final Map<String, BigDecimal> completionRatio;
    /** 缓存读取倍率。 */
    @JsonProperty("cache_ratio")
    private final Map<String, BigDecimal> cacheRatio;
    /** 缓存创建倍率。 */
    @JsonProperty("create_cache_ratio")
    private final Map<String, BigDecimal> createCacheRatio;
    /** 模型固定价格。 */
    @JsonProperty("model_price")
    private final Map<String, BigDecimal> modelPrice;

    public RatioExportSnapshot(Map<String, BigDecimal> modelRatio,
                               Map<String, BigDecimal> completionRatio,
                               Map<String, BigDecimal> cacheRatio,
                               Map<String, BigDecimal> createCacheRatio,
                               Map<String, BigDecimal> modelPrice) {
        this.modelRatio = modelRatio;
        this.completionRatio = completionRatio;
        this.cacheRatio = cacheRatio;
        this.createCacheRatio = createCacheRatio;
        this.modelPrice = modelPrice;
    }

    public Map<String, BigDecimal> getModelRatio() {
        return modelRatio;
    }

    public Map<String, BigDecimal> getCompletionRatio() {
        return completionRatio;
    }

    public Map<String, BigDecimal> getCacheRatio() {
        return cacheRatio;
    }

    public Map<String, BigDecimal> getCreateCacheRatio() {
        return createCacheRatio;
    }

    public Map<String, BigDecimal> getModelPrice() {
        return modelPrice;
    }
}
