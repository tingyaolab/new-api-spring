package com.tingyao.ai.newapi.domain.billing.model;

import com.tingyao.ai.newapi.domain.billing.display.BillingDisplayConstants;

import java.math.BigDecimal;

public class TextQuotaRequest {

    private final int promptTokens;
    private final int completionTokens;
    private final int cachedTokens;
    private final int cacheCreationTokens;
    private final int cacheCreation5mTokens;
    private final int cacheCreation1hTokens;
    private final int imageTokens;
    private final int audioTokens;
    private final int completionAudioTokens;
    private final String usageSemantic;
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
    private final BigDecimal quotaPerUnit;
    private final BigDecimal cost;
    private final Integer channelType;

    public TextQuotaRequest(int promptTokens,
                            int completionTokens,
                            int cachedTokens,
                            int cacheCreationTokens,
                            int imageTokens,
                            int audioTokens,
                            BigDecimal modelRatio,
                            BigDecimal groupRatio,
                            BigDecimal completionRatio,
                            BigDecimal cacheRatio,
                            BigDecimal cacheCreationRatio) {
        this(promptTokens, completionTokens, cachedTokens, cacheCreationTokens, 0, 0, imageTokens, audioTokens, 0, null, modelRatio, groupRatio, completionRatio, cacheRatio, cacheCreationRatio, cacheCreationRatio, cacheCreationRatio.multiply(new BigDecimal("1.6")), BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, false, false, BigDecimal.valueOf(BillingDisplayConstants.DEFAULT_QUOTA_PER_UNIT), null, null);
    }

    public TextQuotaRequest(int promptTokens,
                            int completionTokens,
                            int cachedTokens,
                            int cacheCreationTokens,
                            int cacheCreation5mTokens,
                            int cacheCreation1hTokens,
                            int imageTokens,
                            int audioTokens,
                            int completionAudioTokens,
                            String usageSemantic,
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
                            BigDecimal cost,
                            Integer channelType) {
        this(promptTokens, completionTokens, cachedTokens, cacheCreationTokens, cacheCreation5mTokens, cacheCreation1hTokens,
                imageTokens, audioTokens, completionAudioTokens, usageSemantic, modelRatio, groupRatio, completionRatio,
                cacheRatio, cacheCreationRatio, cacheCreation5mRatio, cacheCreation1hRatio, imageRatio,
                inputAudioPricePerMillionTokens, BigDecimal.ONE, BigDecimal.ONE, false, false, quotaPerUnit, cost, channelType);
    }

    public TextQuotaRequest(int promptTokens,
                            int completionTokens,
                            int cachedTokens,
                            int cacheCreationTokens,
                            int cacheCreation5mTokens,
                            int cacheCreation1hTokens,
                            int imageTokens,
                            int audioTokens,
                            String usageSemantic,
                            BigDecimal modelRatio,
                            BigDecimal groupRatio,
                            BigDecimal completionRatio,
                            BigDecimal cacheRatio,
                            BigDecimal cacheCreationRatio,
                            BigDecimal cacheCreation5mRatio,
                            BigDecimal cacheCreation1hRatio) {
        this(promptTokens, completionTokens, cachedTokens, cacheCreationTokens, cacheCreation5mTokens, cacheCreation1hTokens, imageTokens, audioTokens, 0, usageSemantic, modelRatio, groupRatio, completionRatio, cacheRatio, cacheCreationRatio, cacheCreation5mRatio, cacheCreation1hRatio, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, false, false, BigDecimal.valueOf(BillingDisplayConstants.DEFAULT_QUOTA_PER_UNIT), null, null);
    }

    public TextQuotaRequest(int promptTokens,
                            int completionTokens,
                            int cachedTokens,
                            int cacheCreationTokens,
                            int cacheCreation5mTokens,
                            int cacheCreation1hTokens,
                            int imageTokens,
                            int audioTokens,
                            int completionAudioTokens,
                            String usageSemantic,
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
                            BigDecimal quotaPerUnit,
                            BigDecimal cost,
                            Integer channelType) {
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.cachedTokens = cachedTokens;
        this.cacheCreationTokens = cacheCreationTokens;
        this.cacheCreation5mTokens = cacheCreation5mTokens;
        this.cacheCreation1hTokens = cacheCreation1hTokens;
        this.imageTokens = imageTokens;
        this.audioTokens = audioTokens;
        this.completionAudioTokens = completionAudioTokens;
        this.usageSemantic = usageSemantic;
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
        this.quotaPerUnit = quotaPerUnit;
        this.cost = cost;
        this.channelType = channelType;
    }

    public int getPromptTokens() {
        return promptTokens;
    }

    public int getCompletionTokens() {
        return completionTokens;
    }

    public int getCachedTokens() {
        return cachedTokens;
    }

    public int getCacheCreationTokens() {
        return cacheCreationTokens;
    }

    public int getCacheCreation5mTokens() {
        return cacheCreation5mTokens;
    }

    public int getCacheCreation1hTokens() {
        return cacheCreation1hTokens;
    }

    public int getImageTokens() {
        return imageTokens;
    }

    public int getAudioTokens() {
        return audioTokens;
    }

    public int getCompletionAudioTokens() {
        return completionAudioTokens;
    }

    public String getUsageSemantic() {
        return usageSemantic;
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

    public BigDecimal getQuotaPerUnit() {
        return quotaPerUnit;
    }

    public BigDecimal getCost() {
        return cost;
    }

    public Integer getChannelType() {
        return channelType;
    }
}
