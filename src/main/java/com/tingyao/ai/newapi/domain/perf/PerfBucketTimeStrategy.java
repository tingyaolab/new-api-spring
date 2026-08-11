package com.tingyao.ai.newapi.domain.perf;

/**
 * 桶时间粒度策略
 * 对应 Go setting/perf_metrics_setting/config.go 中的 GetBucketSeconds
 */
public final class PerfBucketTimeStrategy {

    private static final long MINUTE_SECONDS = 60L;
    private static final long FIVE_MINUTE_SECONDS = 300L;
    private static final long HOUR_SECONDS = 3600L;

    private PerfBucketTimeStrategy() {
    }

    /**
     * 根据配置解析桶秒数
     * 未知配置默认 hour
     */
    public static long resolveBucketSeconds(String bucketTime) {
        if (bucketTime == null) {
            return HOUR_SECONDS;
        }
        String normalized = bucketTime.trim().toLowerCase();
        switch (normalized) {
            case "minute":
                return MINUTE_SECONDS;
            case "5min":
                return FIVE_MINUTE_SECONDS;
            case "hour":
            default:
                return HOUR_SECONDS;
        }
    }

    /**
     * 将任意时间戳规约到桶起点
     */
    public static long alignBucketStart(long timestampSeconds, long bucketSeconds) {
        if (bucketSeconds <= 0) {
            return timestampSeconds;
        }
        return timestampSeconds - Math.floorMod(timestampSeconds, bucketSeconds);
    }
}
