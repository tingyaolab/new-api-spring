package com.tingyao.ai.newapi.web.dto.perf;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 单分组性能曲线
 */
public class PerfMetricGroupView {

    private final String group;

    @JsonProperty("avg_ttft_ms")
    private final long avgTtftMs;

    @JsonProperty("avg_latency_ms")
    private final long avgLatencyMs;

    @JsonProperty("success_rate")
    private final double successRate;

    @JsonProperty("avg_tps")
    private final double avgTps;

    private final List<PerfMetricSeriesPointView> series;

    public PerfMetricGroupView(String group,
                               long avgTtftMs,
                               long avgLatencyMs,
                               double successRate,
                               double avgTps,
                               List<PerfMetricSeriesPointView> series) {
        this.group = group;
        this.avgTtftMs = avgTtftMs;
        this.avgLatencyMs = avgLatencyMs;
        this.successRate = successRate;
        this.avgTps = avgTps;
        this.series = series;
    }

    public String getGroup() {
        return group;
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

    public List<PerfMetricSeriesPointView> getSeries() {
        return series;
    }
}
