package com.tingyao.ai.newapi.domain.relay.audio.model;

public class AudioRelayUsageSnapshot {

    private final int inputTextTokens;
    private final int outputTextTokens;
    private final int inputAudioTokens;
    private final int outputAudioTokens;
    private final int totalTokens;

    public AudioRelayUsageSnapshot(int inputTextTokens,
                                   int outputTextTokens,
                                   int inputAudioTokens,
                                   int outputAudioTokens,
                                   int totalTokens) {
        this.inputTextTokens = inputTextTokens;
        this.outputTextTokens = outputTextTokens;
        this.inputAudioTokens = inputAudioTokens;
        this.outputAudioTokens = outputAudioTokens;
        this.totalTokens = totalTokens;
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

    public int getTotalTokens() {
        return totalTokens;
    }

    public boolean hasBillableTokens() {
        return totalTokens > 0 || inputTextTokens > 0 || outputTextTokens > 0
                || inputAudioTokens > 0 || outputAudioTokens > 0;
    }
}
