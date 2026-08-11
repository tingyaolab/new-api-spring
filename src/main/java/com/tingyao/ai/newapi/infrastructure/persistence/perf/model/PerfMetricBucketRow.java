package com.tingyao.ai.newapi.infrastructure.persistence.perf.model;

/**
 * 性能明细聚合桶行
 */
public class PerfMetricBucketRow {

    /** 模型名称 */
    private String modelName;

    /** 使用分组 */
    private String group;

    /** 桶起始时间戳 */
    private Long bucketTs;

    /** 请求次数 */
    private Long requestCount;

    /** 成功次数 */
    private Long successCount;

    /** 总延迟毫秒 */
    private Long totalLatencyMs;

    /** 首 Token 延迟总和 */
    private Long ttftSumMs;

    /** 首 Token 样本数 */
    private Long ttftCount;

    /** 输出 Token 数 */
    private Long outputTokens;

    /** 生成耗时毫秒 */
    private Long generationMs;

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = group;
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

    public Long getTtftSumMs() {
        return ttftSumMs;
    }

    public void setTtftSumMs(Long ttftSumMs) {
        this.ttftSumMs = ttftSumMs;
    }

    public Long getTtftCount() {
        return ttftCount;
    }

    public void setTtftCount(Long ttftCount) {
        this.ttftCount = ttftCount;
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
