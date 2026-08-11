package com.tingyao.ai.newapi.infrastructure.persistence.perf.model;

public class PerfMetricSummaryBucketRow {

    private String modelName;
    private Long bucketTs;
    private Long requestCount;
    private Long successCount;
    private Long totalLatencyMs;
    private Long outputTokens;
    private Long generationMs;

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public Long getBucketTs() {
        return bucketTs;
    }

    public void setBucketTs(Long bucketTs) {
        this.bucketTs = bucketTs;
    }

    public Long getRequestCount() {
        return requestCount;
    }

    public void setRequestCount(Long requestCount) {
        this.requestCount = requestCount;
    }

    public Long getSuccessCount() {
        return successCount;
    }

    public void setSuccessCount(Long successCount) {
        this.successCount = successCount;
    }

    public Long getTotalLatencyMs() {
        return totalLatencyMs;
    }

    public void setTotalLatencyMs(Long totalLatencyMs) {
        this.totalLatencyMs = totalLatencyMs;
    }

    public Long getOutputTokens() {
        return outputTokens;
    }

    public void setOutputTokens(Long outputTokens) {
        this.outputTokens = outputTokens;
    }

    public Long getGenerationMs() {
        return generationMs;
    }

    public void setGenerationMs(Long generationMs) {
        this.generationMs = generationMs;
    }
}
