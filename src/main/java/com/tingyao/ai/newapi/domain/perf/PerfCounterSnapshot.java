package com.tingyao.ai.newapi.domain.perf;

/**
 * 桶计数快照
 * 对应 Go pkg/perf_metrics/types.go 中的 counters
 */
public final class PerfCounterSnapshot {

    private final long requestCount;
    private final long successCount;
    private final long totalLatencyMs;
    private final long ttftSumMs;
    private final long ttftCount;
    private final long outputTokens;
    private final long generationMs;

    public PerfCounterSnapshot(long requestCount,
                               long successCount,
                               long totalLatencyMs,
                               long ttftSumMs,
                               long ttftCount,
                               long outputTokens,
                               long generationMs) {
        this.requestCount = requestCount;
        this.successCount = successCount;
        this.totalLatencyMs = totalLatencyMs;
        this.ttftSumMs = ttftSumMs;
        this.ttftCount = ttftCount;
        this.outputTokens = outputTokens;
        this.generationMs = generationMs;
    }

    public long getRequestCount() {
        return requestCount;
    }

    public long getSuccessCount() {
        return successCount;
    }

    public long getTotalLatencyMs() {
        return totalLatencyMs;
    }

    public long getTtftSumMs() {
        return ttftSumMs;
    }

    public long getTtftCount() {
        return ttftCount;
    }

    public long getOutputTokens() {
        return outputTokens;
    }

    public long getGenerationMs() {
        return generationMs;
    }
}
