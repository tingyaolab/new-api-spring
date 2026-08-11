package com.tingyao.ai.newapi.web.dto.performance;

import com.fasterxml.jackson.annotation.JsonProperty;

public class PerformanceStatsView {

    /** 缓存统计 */
    @JsonProperty("cache_stats")
    private final DiskCacheStatsView cacheStats;

    /** JVM 内存统计 */
    @JsonProperty("memory_stats")
    private final PerformanceMemoryStatsView memoryStats;

    /** 磁盘缓存目录统计 */
    @JsonProperty("disk_cache_info")
    private final DiskCacheInfoView diskCacheInfo;

    /** 磁盘空间统计 */
    @JsonProperty("disk_space_info")
    private final DiskSpaceInfoView diskSpaceInfo;

    /** 性能配置快照 */
    private final PerformanceConfigView config;

    public PerformanceStatsView(DiskCacheStatsView cacheStats,
                                PerformanceMemoryStatsView memoryStats,
                                DiskCacheInfoView diskCacheInfo,
                                DiskSpaceInfoView diskSpaceInfo,
                                PerformanceConfigView config) {
        this.cacheStats = cacheStats;
        this.memoryStats = memoryStats;
        this.diskCacheInfo = diskCacheInfo;
        this.diskSpaceInfo = diskSpaceInfo;
        this.config = config;
    }

    public DiskCacheStatsView getCacheStats() {
        return cacheStats;
    }

    public PerformanceMemoryStatsView getMemoryStats() {
        return memoryStats;
    }

    public DiskCacheInfoView getDiskCacheInfo() {
        return diskCacheInfo;
    }

    public DiskSpaceInfoView getDiskSpaceInfo() {
        return diskSpaceInfo;
    }

    public PerformanceConfigView getConfig() {
        return config;
    }
}
