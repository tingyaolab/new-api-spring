package com.tingyao.ai.newapi.domain.relay.protocol.gemini.model;

import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;

/** Gemini usage 的统一映射结果，保留结算快照与客户端明细。 */
public class GeminiUsageMapping {

    private final RelayUsageSnapshot usageSnapshot;
    private final int reasoningTokens;
    private final int inputTextTokens;
    private final int outputTextTokens;

    public GeminiUsageMapping(RelayUsageSnapshot usageSnapshot,
                              int reasoningTokens,
                              int inputTextTokens,
                              int outputTextTokens) {
        this.usageSnapshot = usageSnapshot;
        this.reasoningTokens = reasoningTokens;
        this.inputTextTokens = inputTextTokens;
        this.outputTextTokens = outputTextTokens;
    }

    public RelayUsageSnapshot getUsageSnapshot() {
        return usageSnapshot;
    }

    public int getReasoningTokens() {
        return reasoningTokens;
    }

    public int getInputTextTokens() {
        return inputTextTokens;
    }

    public int getOutputTextTokens() {
        return outputTextTokens;
    }
}
