package com.tingyao.ai.newapi.domain.perf;

/**
 * Relay 性能采样样本
 * 对应 Go pkg/perf_metrics/types.go 中的 Sample
 */
public final class RelayPerformanceSample {

    /** 模型名称 */
    private final String modelName;

    /** 使用分组 */
    private final String group;

    /** 采样时间戳（秒） */
    private final long timestampSeconds;

    /** 是否成功 */
    private final boolean success;

    /** 总延迟毫秒数 */
    private final long totalLatencyMs;

    /** 首 Token 延迟毫秒数，仅流式有效，非流式为 0 */
    private final long ttftMs;

    /** 生成阶段耗时毫秒数（首字节之后至完成） */
    private final long generationMs;

    /** 输出 Token 数 */
    private final long outputTokens;

    private RelayPerformanceSample(Builder builder) {
        this.modelName = builder.modelName;
        this.group = builder.group;
        this.timestampSeconds = builder.timestampSeconds;
        this.success = builder.success;
        this.totalLatencyMs = builder.totalLatencyMs;
        this.ttftMs = builder.ttftMs;
        this.generationMs = builder.generationMs;
        this.outputTokens = builder.outputTokens;
    }

    public String getModelName() {
        return modelName;
    }

    public String getGroup() {
        return group;
    }

    public long getTimestampSeconds() {
        return timestampSeconds;
    }

    public boolean isSuccess() {
        return success;
    }

    public long getTotalLatencyMs() {
        return totalLatencyMs;
    }

    public long getTtftMs() {
        return ttftMs;
    }

    public long getGenerationMs() {
        return generationMs;
    }

    public long getOutputTokens() {
        return outputTokens;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String modelName;
        private String group;
        private long timestampSeconds;
        private boolean success;
        private long totalLatencyMs;
        private long ttftMs;
        private long generationMs;
        private long outputTokens;

        public Builder modelName(String modelName) {
            this.modelName = modelName;
            return this;
        }

        public Builder group(String group) {
            this.group = group;
            return this;
        }

        public Builder timestampSeconds(long timestampSeconds) {
            this.timestampSeconds = timestampSeconds;
            return this;
        }

        public Builder success(boolean success) {
            this.success = success;
            return this;
        }

        public Builder totalLatencyMs(long totalLatencyMs) {
            this.totalLatencyMs = totalLatencyMs;
            return this;
        }

        public Builder ttftMs(long ttftMs) {
            this.ttftMs = ttftMs;
            return this;
        }

        public Builder generationMs(long generationMs) {
            this.generationMs = generationMs;
            return this;
        }

        public Builder outputTokens(long outputTokens) {
            this.outputTokens = outputTokens;
            return this;
        }

        public RelayPerformanceSample build() {
            return new RelayPerformanceSample(this);
        }
    }
}
