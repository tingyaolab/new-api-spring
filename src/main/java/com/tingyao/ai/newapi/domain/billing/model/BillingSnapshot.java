package com.tingyao.ai.newapi.domain.billing.model;

import java.math.BigDecimal;

public class BillingSnapshot {

    private final String modelName;
    private final String group;
    private final Integer channelType;
    private final int promptTokens;
    private final int maxTokens;
    private final BigDecimal modelRatio;
    private final BigDecimal groupRatio;
    private final BigDecimal completionRatio;
    private final BigDecimal cacheRatio;
    private final BigDecimal cacheCreationRatio;
    private final BigDecimal cacheCreation5mRatio;
    private final BigDecimal cacheCreation1hRatio;
    private final BigDecimal imageRatio;
    private final BigDecimal inputAudioPricePerMillionTokens;
    private final BigDecimal audioRatio;
    private final BigDecimal audioCompletionRatio;
    private final boolean audioRatioConfigured;
    private final boolean audioCompletionRatioConfigured;
    private final boolean usePrice;
    private final BigDecimal modelPrice;
    private final boolean useTieredExpression;
    private final String tieredExpression;
    private final int toolCallSurchargeQuota;
    private final BigDecimal quotaPerUnit;
    private final int reservedQuota;
    private final boolean trustQuotaBypassed;

    public BillingSnapshot(String modelName,
                           String group,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, null, promptTokens, maxTokens, modelRatio, groupRatio, BigDecimal.ONE, BigDecimal.ONE, new BigDecimal("1.25"), quotaPerUnit, reservedQuota);
    }

    public BillingSnapshot(String modelName,
                           String group,
                           Integer channelType,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, channelType, promptTokens, maxTokens, modelRatio, groupRatio, BigDecimal.ONE, BigDecimal.ONE, new BigDecimal("1.25"), quotaPerUnit, reservedQuota);
    }

    public BillingSnapshot(String modelName,
                           String group,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal completionRatio,
                           BigDecimal cacheRatio,
                           BigDecimal cacheCreationRatio,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, null, promptTokens, maxTokens, modelRatio, groupRatio, completionRatio, cacheRatio, cacheCreationRatio, cacheCreationRatio, cacheCreationRatio.multiply(new BigDecimal("1.6")), quotaPerUnit, reservedQuota);
    }

    public BillingSnapshot(String modelName,
                           String group,
                           Integer channelType,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal completionRatio,
                           BigDecimal cacheRatio,
                           BigDecimal cacheCreationRatio,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, channelType, promptTokens, maxTokens, modelRatio, groupRatio, completionRatio, cacheRatio, cacheCreationRatio, cacheCreationRatio, cacheCreationRatio.multiply(new BigDecimal("1.6")), quotaPerUnit, reservedQuota);
    }

    public BillingSnapshot(String modelName,
                           String group,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal completionRatio,
                           BigDecimal cacheRatio,
                           BigDecimal cacheCreationRatio,
                           BigDecimal cacheCreation5mRatio,
                           BigDecimal cacheCreation1hRatio,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, null, promptTokens, maxTokens, modelRatio, groupRatio, completionRatio, cacheRatio, cacheCreationRatio, cacheCreation5mRatio, cacheCreation1hRatio, quotaPerUnit, reservedQuota);
    }

    public BillingSnapshot(String modelName,
                           String group,
                           Integer channelType,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal completionRatio,
                           BigDecimal cacheRatio,
                           BigDecimal cacheCreationRatio,
                           BigDecimal cacheCreation5mRatio,
                           BigDecimal cacheCreation1hRatio,
                           BigDecimal imageRatio,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, channelType, promptTokens, maxTokens, modelRatio, groupRatio, completionRatio, cacheRatio, cacheCreationRatio, cacheCreation5mRatio, cacheCreation1hRatio, imageRatio, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, false, false, false, BigDecimal.ZERO, quotaPerUnit, reservedQuota);
    }

    public BillingSnapshot(String modelName,
                           String group,
                           Integer channelType,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal completionRatio,
                           BigDecimal cacheRatio,
                           BigDecimal cacheCreationRatio,
                           BigDecimal cacheCreation5mRatio,
                           BigDecimal cacheCreation1hRatio,
                           BigDecimal imageRatio,
                           BigDecimal inputAudioPricePerMillionTokens,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, channelType, promptTokens, maxTokens, modelRatio, groupRatio, completionRatio, cacheRatio, cacheCreationRatio, cacheCreation5mRatio, cacheCreation1hRatio, imageRatio, inputAudioPricePerMillionTokens, BigDecimal.ONE, BigDecimal.ONE, false, false, false, BigDecimal.ZERO, quotaPerUnit, reservedQuota);
    }

    public BillingSnapshot(String modelName,
                           String group,
                           Integer channelType,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal completionRatio,
                           BigDecimal cacheRatio,
                           BigDecimal cacheCreationRatio,
                           BigDecimal cacheCreation5mRatio,
                           BigDecimal cacheCreation1hRatio,
                           BigDecimal imageRatio,
                           BigDecimal inputAudioPricePerMillionTokens,
                           BigDecimal audioRatio,
                           BigDecimal audioCompletionRatio,
                           boolean audioRatioConfigured,
                           boolean audioCompletionRatioConfigured,
                           boolean usePrice,
                           BigDecimal modelPrice,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, channelType, promptTokens, maxTokens, modelRatio, groupRatio, completionRatio, cacheRatio,
                cacheCreationRatio, cacheCreation5mRatio, cacheCreation1hRatio, imageRatio, inputAudioPricePerMillionTokens,
                audioRatio, audioCompletionRatio, audioRatioConfigured, audioCompletionRatioConfigured, usePrice, modelPrice,
                false, null, 0, quotaPerUnit, reservedQuota);
    }

    public BillingSnapshot(String modelName,
                           String group,
                           Integer channelType,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal completionRatio,
                           BigDecimal cacheRatio,
                           BigDecimal cacheCreationRatio,
                           BigDecimal cacheCreation5mRatio,
                           BigDecimal cacheCreation1hRatio,
                           BigDecimal imageRatio,
                           BigDecimal inputAudioPricePerMillionTokens,
                           BigDecimal audioRatio,
                           BigDecimal audioCompletionRatio,
                           boolean audioRatioConfigured,
                           boolean audioCompletionRatioConfigured,
                           boolean usePrice,
                           BigDecimal modelPrice,
                           boolean useTieredExpression,
                           String tieredExpression,
                           int toolCallSurchargeQuota,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, channelType, promptTokens, maxTokens, modelRatio, groupRatio, completionRatio, cacheRatio,
                cacheCreationRatio, cacheCreation5mRatio, cacheCreation1hRatio, imageRatio, inputAudioPricePerMillionTokens,
                audioRatio, audioCompletionRatio, audioRatioConfigured, audioCompletionRatioConfigured, usePrice, modelPrice,
                useTieredExpression, tieredExpression, toolCallSurchargeQuota, quotaPerUnit, reservedQuota, false);
    }

    public BillingSnapshot(String modelName,
                           String group,
                           Integer channelType,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal completionRatio,
                           BigDecimal cacheRatio,
                           BigDecimal cacheCreationRatio,
                           BigDecimal cacheCreation5mRatio,
                           BigDecimal cacheCreation1hRatio,
                           BigDecimal imageRatio,
                           BigDecimal inputAudioPricePerMillionTokens,
                           BigDecimal audioRatio,
                           BigDecimal audioCompletionRatio,
                           boolean audioRatioConfigured,
                           boolean audioCompletionRatioConfigured,
                           boolean usePrice,
                           BigDecimal modelPrice,
                           boolean useTieredExpression,
                           String tieredExpression,
                           int toolCallSurchargeQuota,
                           BigDecimal quotaPerUnit,
                           int reservedQuota,
                           boolean trustQuotaBypassed) {
        this.modelName = modelName;
        this.group = group;
        this.channelType = channelType;
        this.promptTokens = promptTokens;
        this.maxTokens = maxTokens;
        this.modelRatio = modelRatio;
        this.groupRatio = groupRatio;
        this.completionRatio = completionRatio;
        this.cacheRatio = cacheRatio;
        this.cacheCreationRatio = cacheCreationRatio;
        this.cacheCreation5mRatio = cacheCreation5mRatio;
        this.cacheCreation1hRatio = cacheCreation1hRatio;
        this.imageRatio = imageRatio;
        this.inputAudioPricePerMillionTokens = inputAudioPricePerMillionTokens;
        this.audioRatio = audioRatio;
        this.audioCompletionRatio = audioCompletionRatio;
        this.audioRatioConfigured = audioRatioConfigured;
        this.audioCompletionRatioConfigured = audioCompletionRatioConfigured;
        this.usePrice = usePrice;
        this.modelPrice = modelPrice;
        this.useTieredExpression = useTieredExpression;
        this.tieredExpression = tieredExpression;
        this.toolCallSurchargeQuota = toolCallSurchargeQuota;
        this.quotaPerUnit = quotaPerUnit;
        this.reservedQuota = reservedQuota;
        this.trustQuotaBypassed = trustQuotaBypassed;
    }

    public BillingSnapshot(String modelName,
                           String group,
                           Integer channelType,
                           int promptTokens,
                           int maxTokens,
                           BigDecimal modelRatio,
                           BigDecimal groupRatio,
                           BigDecimal completionRatio,
                           BigDecimal cacheRatio,
                           BigDecimal cacheCreationRatio,
                           BigDecimal cacheCreation5mRatio,
                           BigDecimal cacheCreation1hRatio,
                           BigDecimal quotaPerUnit,
                           int reservedQuota) {
        this(modelName, group, channelType, promptTokens, maxTokens, modelRatio, groupRatio, completionRatio, cacheRatio, cacheCreationRatio, cacheCreation5mRatio, cacheCreation1hRatio, BigDecimal.ONE, quotaPerUnit, reservedQuota);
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

    public int getPromptTokens() {
        return promptTokens;
    }

    public int getMaxTokens() {
        return maxTokens;
    }

    public BigDecimal getModelRatio() {
        return modelRatio;
    }

    public BigDecimal getGroupRatio() {
        return groupRatio;
    }

    public BigDecimal getCompletionRatio() {
        return completionRatio;
    }

    public BigDecimal getCacheRatio() {
        return cacheRatio;
    }

    public BigDecimal getCacheCreationRatio() {
        return cacheCreationRatio;
    }

    public BigDecimal getCacheCreation5mRatio() {
        return cacheCreation5mRatio;
    }

    public BigDecimal getCacheCreation1hRatio() {
        return cacheCreation1hRatio;
    }

    public BigDecimal getImageRatio() {
        return imageRatio;
    }

    public BigDecimal getInputAudioPricePerMillionTokens() {
        return inputAudioPricePerMillionTokens;
    }

    public BigDecimal getAudioRatio() {
        return audioRatio;
    }

    public BigDecimal getAudioCompletionRatio() {
        return audioCompletionRatio;
    }

    public boolean isAudioRatioConfigured() {
        return audioRatioConfigured;
    }

    public boolean isAudioCompletionRatioConfigured() {
        return audioCompletionRatioConfigured;
    }

    public boolean isUsePrice() {
        return usePrice;
    }

    public BigDecimal getModelPrice() {
        return modelPrice;
    }

    public boolean isUseTieredExpression() {
        return useTieredExpression;
    }

    public String getTieredExpression() {
        return tieredExpression;
    }

    public int getToolCallSurchargeQuota() {
        return toolCallSurchargeQuota;
    }

    public BigDecimal getQuotaPerUnit() {
        return quotaPerUnit;
    }

    public int getReservedQuota() {
        return reservedQuota;
    }

    public boolean isTrustQuotaBypassed() {
        return trustQuotaBypassed;
    }
}
