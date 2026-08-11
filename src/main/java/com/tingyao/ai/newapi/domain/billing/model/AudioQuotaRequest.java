package com.tingyao.ai.newapi.domain.billing.model;

import java.math.BigDecimal;

public class AudioQuotaRequest {

    private final int inputTextTokens;
    private final int outputTextTokens;
    private final int inputAudioTokens;
    private final int outputAudioTokens;
    private final BigDecimal modelRatio;
    private final BigDecimal groupRatio;
    private final BigDecimal completionRatio;
    private final BigDecimal audioRatio;
    private final BigDecimal audioCompletionRatio;

    public AudioQuotaRequest(int inputTextTokens,
                             int outputTextTokens,
                             int inputAudioTokens,
                             int outputAudioTokens,
                             BigDecimal modelRatio,
                             BigDecimal groupRatio,
                             BigDecimal completionRatio,
                             BigDecimal audioRatio,
                             BigDecimal audioCompletionRatio) {
        this.inputTextTokens = inputTextTokens;
        this.outputTextTokens = outputTextTokens;
        this.inputAudioTokens = inputAudioTokens;
        this.outputAudioTokens = outputAudioTokens;
        this.modelRatio = modelRatio;
        this.groupRatio = groupRatio;
        this.completionRatio = completionRatio;
        this.audioRatio = audioRatio;
        this.audioCompletionRatio = audioCompletionRatio;
    }

    public int getInputTextTokens() {
        return inputTextTokens;
    }

    public int getOutputTextTokens() {
        return outputTextTokens;
    }

    public int getInputAudioTokens() {
        return inputAudioTokens;
    }

    public int getOutputAudioTokens() {
        return outputAudioTokens;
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

    public BigDecimal getAudioRatio() {
        return audioRatio;
    }

    public BigDecimal getAudioCompletionRatio() {
        return audioCompletionRatio;
    }
}
