package com.tingyao.ai.newapi.support.web.body;

import com.tingyao.ai.newapi.support.web.body.model.BodyStorageMetricsSnapshot;
import org.springframework.stereotype.Component;

/** 维护 Go DiskCacheStats 对应的进程内原子状态。 */
@Component
public class BodyStorageMetrics {

    private long activeDiskFiles;
    private long currentDiskUsageBytes;
    private long activeMemoryBuffers;
    private long currentMemoryUsageBytes;
    private long diskCacheHits;
    private long memoryCacheHits;

    public synchronized boolean tryReserveDisk(long bytes, long maxBytes) {
        if (bytes < 0L || maxBytes < 0L || bytes > maxBytes - currentDiskUsageBytes) {
            return false;
        }
        currentDiskUsageBytes += bytes;
        return true;
    }

    public synchronized void releaseDiskReservation(long bytes) {
        currentDiskUsageBytes = Math.max(0L, currentDiskUsageBytes - Math.max(0L, bytes));
    }

    public synchronized void activateDiskStorage() {
        activeDiskFiles++;
        diskCacheHits++;
    }

    public synchronized void releaseDiskStorage(long size) {
        activeDiskFiles = Math.max(0L, activeDiskFiles - 1L);
        releaseDiskReservation(size);
    }

    public synchronized void activateMemoryStorage(long size) {
        activeMemoryBuffers++;
        currentMemoryUsageBytes += Math.max(0L, size);
        memoryCacheHits++;
    }

    public synchronized void releaseMemoryStorage(long size) {
        activeMemoryBuffers = Math.max(0L, activeMemoryBuffers - 1L);
        currentMemoryUsageBytes = Math.max(0L, currentMemoryUsageBytes - Math.max(0L, size));
    }

    public synchronized void resetHits() {
        diskCacheHits = 0L;
        memoryCacheHits = 0L;
    }

    public synchronized BodyStorageMetricsSnapshot snapshot() {
        return new BodyStorageMetricsSnapshot(
                activeDiskFiles,
                currentDiskUsageBytes,
                activeMemoryBuffers,
                currentMemoryUsageBytes,
                diskCacheHits,
                memoryCacheHits
        );
    }
}
