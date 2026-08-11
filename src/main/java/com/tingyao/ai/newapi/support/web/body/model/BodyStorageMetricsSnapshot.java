package com.tingyao.ai.newapi.support.web.body.model;

/** 请求体缓存计数器快照。 */
public class BodyStorageMetricsSnapshot {

    /** 活跃磁盘文件数。 */
    private final long activeDiskFiles;
    /** 当前已预留磁盘字节数。 */
    private final long currentDiskUsageBytes;
    /** 活跃内存缓冲区数。 */
    private final long activeMemoryBuffers;
    /** 当前内存缓冲区字节数。 */
    private final long currentMemoryUsageBytes;
    /** 磁盘缓存命中数。 */
    private final long diskCacheHits;
    /** 内存缓存命中数。 */
    private final long memoryCacheHits;

    public BodyStorageMetricsSnapshot(long activeDiskFiles,
                                      long currentDiskUsageBytes,
                                      long activeMemoryBuffers,
                                      long currentMemoryUsageBytes,
                                      long diskCacheHits,
                                      long memoryCacheHits) {
        this.activeDiskFiles = activeDiskFiles;
        this.currentDiskUsageBytes = currentDiskUsageBytes;
        this.activeMemoryBuffers = activeMemoryBuffers;
        this.currentMemoryUsageBytes = currentMemoryUsageBytes;
        this.diskCacheHits = diskCacheHits;
        this.memoryCacheHits = memoryCacheHits;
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
}
