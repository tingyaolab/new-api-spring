package com.tingyao.ai.newapi.web.dto.performance;

import com.fasterxml.jackson.annotation.JsonProperty;

public class DiskCacheStatsView {

    /** 当前磁盘缓存文件数 */
    @JsonProperty("active_disk_files")
    private final long activeDiskFiles;

    /** 当前磁盘缓存字节数 */
    @JsonProperty("current_disk_usage_bytes")
    private final long currentDiskUsageBytes;

    /** 当前内存缓存数量 */
    @JsonProperty("active_memory_buffers")
    private final long activeMemoryBuffers;

    /** 当前内存缓存字节数 */
    @JsonProperty("current_memory_usage_bytes")
    private final long currentMemoryUsageBytes;

    /** 磁盘缓存命中次数 */
    @JsonProperty("disk_cache_hits")
    private final long diskCacheHits;

    /** 内存缓存命中次数 */
    @JsonProperty("memory_cache_hits")
    private final long memoryCacheHits;

    /** 磁盘缓存上限 */
    @JsonProperty("disk_cache_max_bytes")
    private final long diskCacheMaxBytes;

    /** 磁盘缓存触发阈值 */
    @JsonProperty("disk_cache_threshold_bytes")
    private final long diskCacheThresholdBytes;

    public DiskCacheStatsView(long activeDiskFiles,
                              long currentDiskUsageBytes,
                              long activeMemoryBuffers,
                              long currentMemoryUsageBytes,
                              long diskCacheHits,
                              long memoryCacheHits,
                              long diskCacheMaxBytes,
                              long diskCacheThresholdBytes) {
        this.activeDiskFiles = activeDiskFiles;
        this.currentDiskUsageBytes = currentDiskUsageBytes;
        this.activeMemoryBuffers = activeMemoryBuffers;
        this.currentMemoryUsageBytes = currentMemoryUsageBytes;
        this.diskCacheHits = diskCacheHits;
        this.memoryCacheHits = memoryCacheHits;
        this.diskCacheMaxBytes = diskCacheMaxBytes;
        this.diskCacheThresholdBytes = diskCacheThresholdBytes;
    }

    public long getActiveDiskFiles() {
        return activeDiskFiles;
    }

    public long getCurrentDiskUsageBytes() {
        return currentDiskUsageBytes;
    }

    public long getActiveMemoryBuffers() {
        return activeMemoryBuffers;
    }

    public long getCurrentMemoryUsageBytes() {
        return currentMemoryUsageBytes;
    }

    public long getDiskCacheHits() {
        return diskCacheHits;
    }

    public long getMemoryCacheHits() {
        return memoryCacheHits;
    }

    public long getDiskCacheMaxBytes() {
        return diskCacheMaxBytes;
    }

    public long getDiskCacheThresholdBytes() {
        return diskCacheThresholdBytes;
    }
}
