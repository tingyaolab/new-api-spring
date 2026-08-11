package com.tingyao.ai.newapi.domain.relay.realtime.openai.model;

import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;

/** 统一承载 Realtime 文本和音频 token，用于分段扣费与最终日志。 */
public class OpenAiRealtimeUsage {

    private final int inputTextTokens;
    private final int outputTextTokens;
    private final int inputAudioTokens;
    private final int outputAudioTokens;

    public OpenAiRealtimeUsage(int inputTextTokens, int outputTextTokens,
                               int inputAudioTokens, int outputAudioTokens) {
        this.inputTextTokens = Math.max(0, inputTextTokens);
        this.outputTextTokens = Math.max(0, outputTextTokens);
        this.inputAudioTokens = Math.max(0, inputAudioTokens);
        this.outputAudioTokens = Math.max(0, outputAudioTokens);
    }

    public static OpenAiRealtimeUsage empty() {
        return new OpenAiRealtimeUsage(0, 0, 0, 0);
    }

    public OpenAiRealtimeUsage add(OpenAiRealtimeUsage other) {
        if (other == null) {
            return this;
        }
        return new OpenAiRealtimeUsage(
                safeAdd(inputTextTokens, other.inputTextTokens),
                safeAdd(outputTextTokens, other.outputTextTokens),
                safeAdd(inputAudioTokens, other.inputAudioTokens),
                safeAdd(outputAudioTokens, other.outputAudioTokens));
    }

    public int getTotalTokens() {
        return safeAdd(safeAdd(inputTextTokens, outputTextTokens),
                safeAdd(inputAudioTokens, outputAudioTokens));
    }

    public AudioRelayUsageSnapshot toAudioRelayUsageSnapshot() {
        return new AudioRelayUsageSnapshot(inputTextTokens, outputTextTokens,
                inputAudioTokens, outputAudioTokens, getTotalTokens());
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

    private int safeAdd(int left, int right) {
        long value = (long) left + right;
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }
}
