package com.tingyao.ai.newapi.web.dto.perf;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class PerfModelSummaryView {

    @JsonProperty("model_name")
    private final String modelName;

    @JsonProperty("avg_latency_ms")
    private final long avgLatencyMs;

    @JsonProperty("success_rate")
    private final double successRate;

    @JsonProperty("avg_tps")
    private final double avgTps;

    @JsonProperty("recent_success_rates")
    private final List<Double> recentSuccessRates;

    @JsonProperty("request_count")
    private final long requestCount;

    public PerfModelSummaryView(String modelName,
                                long avgLatencyMs,
                                double successRate,
                                double avgTps,
                                List<Double> recentSuccessRates,
                                long requestCount) {
        this.modelName = modelName;
        this.avgLatencyMs = avgLatencyMs;
        this.successRate = successRate;
        this.avgTps = avgTps;
        this.recentSuccessRates = recentSuccessRates;
        this.requestCount = requestCount;
    }

    public String getModelName() {
        return modelName;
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

    public List<Double> getRecentSuccessRates() {
        return recentSuccessRates;
    }

    public long getRequestCount() {
        return requestCount;
    }
}
