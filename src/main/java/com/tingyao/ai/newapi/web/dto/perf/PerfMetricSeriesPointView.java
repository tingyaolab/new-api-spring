package com.tingyao.ai.newapi.web.dto.perf;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 单个性能时间桶
 */
public class PerfMetricSeriesPointView {

    private final long ts;

    @JsonProperty("avg_ttft_ms")
    private final long avgTtftMs;

    @JsonProperty("avg_latency_ms")
    private final long avgLatencyMs;

    @JsonProperty("success_rate")
    private final double successRate;

    @JsonProperty("avg_tps")
    private final double avgTps;

    public PerfMetricSeriesPointView(long ts, long avgTtftMs, long avgLatencyMs, double successRate, double avgTps) {
        this.ts = ts;
        this.avgTtftMs = avgTtftMs;
        this.avgLatencyMs = avgLatencyMs;
        this.successRate = successRate;
        this.avgTps = avgTps;
    }

    public long getTs() {
        return ts;
    }

    public long getAvgTtftMs() {
        return avgTtftMs;
    }

    public long getAvgLatencyMs() {
        return avgLatencyMs;
    }

    public double getSuccessRate() {
        return successRate;
    }

    public double getAvgTps() {
        return avgTps;
    }
}
