package com.tingyao.ai.newapi.web.dto.billing;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.util.List;

public class PricingModelView {
    /** 模型名称。 */
    private final String modelName;
    /** 模型说明。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private final String description;
    /** 模型图标。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private final String icon;
    /** 模型标签。 */
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    private final String tags;
    /** 供应商标识。 */
    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    private final int vendorId;
    /** 计费类型：0 按倍率，1 按固定价格。 */
    private final int quotaType;
    /** 模型输入倍率。 */
    private final BigDecimal modelRatio;
    /** 模型固定价格，未配置时省略。 */
    private final BigDecimal modelPrice;
    /** 模型归属方。 */
    private final String ownerBy;
    /** 模型输出倍率。 */
    private final BigDecimal completionRatio;
    /** 缓存读取倍率，未配置时省略。 */
    private final BigDecimal cacheRatio;
    /** 缓存创建倍率，未配置时省略。 */
    private final BigDecimal createCacheRatio;
    /** 图片输入倍率，未配置时省略。 */
    private final BigDecimal imageRatio;
    /** 音频输入倍率，未配置时省略。 */
    private final BigDecimal audioRatio;
    /** 音频输出倍率，未配置时省略。 */
    private final BigDecimal audioCompletionRatio;
    /** 启用该模型的分组。 */
    private final List<String> enableGroups;
    /** 模型支持的接口类型。 */
    private final List<String> supportedEndpointTypes;
    /** 阶梯计费模式，未配置时省略。 */
    private final String billingMode;
    /** 阶梯计费表达式，未配置时省略。 */
    private final String billingExpr;
    /** 模型级定价版本，未配置时省略。 */
    private String pricingVersion;

    public PricingModelView(String modelName, String description, String icon, String tags, int vendorId,
                            int quotaType, BigDecimal modelRatio, BigDecimal modelPrice,
                            BigDecimal completionRatio, BigDecimal cacheRatio, BigDecimal createCacheRatio,
                            BigDecimal imageRatio, BigDecimal audioRatio, BigDecimal audioCompletionRatio,
                            List<String> enableGroups, List<String> supportedEndpointTypes,
                            String billingMode, String billingExpr) {
        this.modelName = modelName;
        this.description = description;
        this.icon = icon;
        this.tags = tags;
        this.vendorId = vendorId;
        this.quotaType = quotaType;
        this.modelRatio = modelRatio;
        this.modelPrice = modelPrice;
        this.ownerBy = "";
        this.completionRatio = completionRatio;
        this.cacheRatio = cacheRatio;
        this.createCacheRatio = createCacheRatio;
        this.imageRatio = imageRatio;
        this.audioRatio = audioRatio;
        this.audioCompletionRatio = audioCompletionRatio;
        this.enableGroups = enableGroups;
        this.supportedEndpointTypes = supportedEndpointTypes;
        this.billingMode = billingMode;
        this.billingExpr = billingExpr;
    }

    public void setPricingVersion(String pricingVersion) { this.pricingVersion = pricingVersion; }
    public String getModelName() { return modelName; }
    public String getDescription() { return description; }
    public String getIcon() { return icon; }
    public String getTags() { return tags; }
    public int getVendorId() { return vendorId; }
    public int getQuotaType() { return quotaType; }
    public BigDecimal getModelRatio() { return modelRatio; }
    public BigDecimal getModelPrice() { return modelPrice; }
    public String getOwnerBy() { return ownerBy; }
    public BigDecimal getCompletionRatio() { return completionRatio; }
    public BigDecimal getCacheRatio() { return cacheRatio; }
    public BigDecimal getCreateCacheRatio() { return createCacheRatio; }
    public BigDecimal getImageRatio() { return imageRatio; }
    public BigDecimal getAudioRatio() { return audioRatio; }
    public BigDecimal getAudioCompletionRatio() { return audioCompletionRatio; }
    public List<String> getEnableGroups() { return enableGroups; }
    public List<String> getSupportedEndpointTypes() { return supportedEndpointTypes; }
    public String getBillingMode() { return billingMode; }
    public String getBillingExpr() { return billingExpr; }
    public String getPricingVersion() { return pricingVersion; }
}
