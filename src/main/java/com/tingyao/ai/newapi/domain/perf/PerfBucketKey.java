package com.tingyao.ai.newapi.domain.perf;

import java.util.Objects;

/**
 * 性能采样聚合桶键
 * 对应 Go pkg/perf_metrics/types.go 中的 bucketKey
 */
public final class PerfBucketKey {

    /** 模型名称 */
    private final String modelName;

    /** 使用分组 */
    private final String group;

    /** 桶起始时间戳（秒） */
    private final long bucketTs;

    public PerfBucketKey(String modelName, String group, long bucketTs) {
        this.modelName = modelName;
        this.group = group;
        this.bucketTs = bucketTs;
    }

    public String getModelName() {
        return modelName;
    }

    public String getGroup() {
        return group;
    }

    public long getBucketTs() {
        return bucketTs;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof PerfBucketKey)) {
            return false;
        }
        PerfBucketKey that = (PerfBucketKey) other;
        return bucketTs == that.bucketTs
                && Objects.equals(modelName, that.modelName)
                && Objects.equals(group, that.group);
    }

    @Override
    public int hashCode() {
        return Objects.hash(modelName, group, bucketTs);
    }
}
