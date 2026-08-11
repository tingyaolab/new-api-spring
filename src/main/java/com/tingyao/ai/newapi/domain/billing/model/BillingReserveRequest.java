package com.tingyao.ai.newapi.domain.billing.model;

import java.math.BigDecimal;

public class BillingReserveRequest {

    private final String requestId;
    private final Integer userId;
    private final Integer tokenId;
    private final String modelName;
    private final String group;
    private final Integer channelType;
    private final int webSearchPreviewCallCount;
    private final int promptTokens;
    private final int maxTokens;
    private final BigDecimal fixedPriceMultiplier;
    private final TieredRequestInput tieredRequestInput;

    public BillingReserveRequest(Integer userId,
                                 Integer tokenId,
                                 String modelName,
                                 String group,
                                 int promptTokens,
                                 int maxTokens) {
        this(null, userId, tokenId, modelName, group, null, 0, promptTokens, maxTokens, BigDecimal.ONE);
    }

    public BillingReserveRequest(String requestId,
                                 Integer userId,
                                 Integer tokenId,
                                 String modelName,
                                 String group,
                                 Integer channelType,
                                 int promptTokens,
                                 int maxTokens) {
        this(requestId, userId, tokenId, modelName, group, channelType, 0, promptTokens, maxTokens, BigDecimal.ONE);
    }

    public BillingReserveRequest(Integer userId,
                                 Integer tokenId,
                                 String modelName,
                                 String group,
                                 Integer channelType,
                                 int promptTokens,
                                 int maxTokens) {
        this(null, userId, tokenId, modelName, group, channelType, 0, promptTokens, maxTokens, BigDecimal.ONE);
    }

    public BillingReserveRequest(Integer userId,
                                 Integer tokenId,
                                 String modelName,
                                 String group,
                                 Integer channelType,
                                 int webSearchPreviewCallCount,
                                 int promptTokens,
                                 int maxTokens) {
        this(null, userId, tokenId, modelName, group, channelType, webSearchPreviewCallCount, promptTokens, maxTokens, BigDecimal.ONE);
    }

    public BillingReserveRequest(String requestId,
                                 Integer userId,
                                 Integer tokenId,
                                 String modelName,
                                 String group,
                                 Integer channelType,
                                 int webSearchPreviewCallCount,
                                 int promptTokens,
                                 int maxTokens) {
        this(requestId, userId, tokenId, modelName, group, channelType, webSearchPreviewCallCount, promptTokens, maxTokens,
                BigDecimal.ONE);
    }

    /** 固定价格模型可带有受校验的请求维度倍率，例如图像请求的 n。 */
    public BillingReserveRequest(String requestId,
                                 Integer userId,
                                 Integer tokenId,
                                 String modelName,
                                 String group,
                                 Integer channelType,
                                 int webSearchPreviewCallCount,
                                 int promptTokens,
                                 int maxTokens,
                                 BigDecimal fixedPriceMultiplier) {
        this(requestId, userId, tokenId, modelName, group, channelType, webSearchPreviewCallCount,
                promptTokens, maxTokens, fixedPriceMultiplier, TieredRequestInput.empty());
    }

    public BillingReserveRequest(String requestId,
                                 Integer userId,
                                 Integer tokenId,
                                 String modelName,
                                 String group,
                                 Integer channelType,
                                 int webSearchPreviewCallCount,
                                 int promptTokens,
                                 int maxTokens,
                                 BigDecimal fixedPriceMultiplier,
                                 TieredRequestInput tieredRequestInput) {
        this.requestId = requestId;
        this.userId = userId;
        this.tokenId = tokenId;
        this.modelName = modelName;
        this.group = group;
        this.channelType = channelType;
        this.webSearchPreviewCallCount = webSearchPreviewCallCount;
        this.promptTokens = promptTokens;
        this.maxTokens = maxTokens;
        this.fixedPriceMultiplier = fixedPriceMultiplier == null ? BigDecimal.ONE : fixedPriceMultiplier;
        this.tieredRequestInput = tieredRequestInput == null ? TieredRequestInput.empty() : tieredRequestInput;
    }

    public String getRequestId() {
        return requestId;
    }

    public Integer getUserId() {
        return userId;
    }

    public Integer getTokenId() {
        return tokenId;
    }

    public String getModelName() {
        return modelName;
    }

    public String getGroup() {
        return group;
    }

    public Integer getChannelType() {
        return channelType;
    }

    public int getWebSearchPreviewCallCount() {
        return webSearchPreviewCallCount;
    }

    public int getPromptTokens() {
        return promptTokens;
    }

    public int getMaxTokens() {
        return maxTokens;
    }

    public BigDecimal getFixedPriceMultiplier() {
        return fixedPriceMultiplier;
    }

    public TieredRequestInput getTieredRequestInput() {
        return tieredRequestInput;
    }
}
