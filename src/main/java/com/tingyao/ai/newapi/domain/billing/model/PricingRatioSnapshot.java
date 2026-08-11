package com.tingyao.ai.newapi.domain.billing.model;

import java.math.BigDecimal;

/** 单个模型在定价目录中的倍率快照。 */
public class PricingRatioSnapshot {
    /** 计费类型：0 按倍率，1 按固定价格。 */
    private final int quotaType;
    /** 模型输入倍率。 */
    private final BigDecimal modelRatio;
    /** 模型固定价格。 */
    private final BigDecimal modelPrice;
    /** 模型输出倍率。 */
    private final BigDecimal completionRatio;
    /** 缓存读取倍率。 */
    private final BigDecimal cacheRatio;
    /** 缓存创建倍率。 */
    private final BigDecimal createCacheRatio;
    /** 图片输入倍率。 */
    private final BigDecimal imageRatio;
    /** 音频输入倍率。 */
    private final BigDecimal audioRatio;
    /** 音频输出倍率。 */
    private final BigDecimal audioCompletionRatio;
    /** 阶梯计费模式。 */
    private final String billingMode;
    /** 阶梯计费表达式。 */
    private final String billingExpr;

    public PricingRatioSnapshot(int quotaType, BigDecimal modelRatio, BigDecimal modelPrice,
                                BigDecimal completionRatio, BigDecimal cacheRatio,
                                BigDecimal createCacheRatio, BigDecimal imageRatio,
                                BigDecimal audioRatio, BigDecimal audioCompletionRatio,
                                String billingMode, String billingExpr) {
        this.quotaType = quotaType;
        this.modelRatio = modelRatio;
        this.modelPrice = modelPrice;
        this.completionRatio = completionRatio;
        this.cacheRatio = cacheRatio;
        this.createCacheRatio = createCacheRatio;
        this.imageRatio = imageRatio;
        this.audioRatio = audioRatio;
        this.audioCompletionRatio = audioCompletionRatio;
        this.billingMode = billingMode;
        this.billingExpr = billingExpr;
    }

    public int getQuotaType() { return quotaType; }
    public BigDecimal getModelRatio() { return modelRatio; }
    public BigDecimal getModelPrice() { return modelPrice; }
    public BigDecimal getCompletionRatio() { return completionRatio; }
    public BigDecimal getCacheRatio() { return cacheRatio; }
    public BigDecimal getCreateCacheRatio() { return createCacheRatio; }
    public BigDecimal getImageRatio() { return imageRatio; }
    public BigDecimal getAudioRatio() { return audioRatio; }
    public BigDecimal getAudioCompletionRatio() { return audioCompletionRatio; }
    public String getBillingMode() { return billingMode; }
    public String getBillingExpr() { return billingExpr; }
}
