package com.tingyao.ai.newapi.web.dto.performance;

import com.fasterxml.jackson.annotation.JsonProperty;

public class PerformanceConfigView {

    /** 是否启用磁盘缓存 */
    @JsonProperty("disk_cache_enabled")
    private final boolean diskCacheEnabled;

    /** 磁盘缓存阈值 MB */
    @JsonProperty("disk_cache_threshold_mb")
    private final int diskCacheThresholdMb;

    /** 磁盘缓存上限 MB */
    @JsonProperty("disk_cache_max_size_mb")
    private final int diskCacheMaxSizeMb;

    /** 磁盘缓存基目录 */
    @JsonProperty("disk_cache_path")
    private final String diskCachePath;

    /** 是否运行在容器中 */
    @JsonProperty("is_running_in_container")
    private final boolean runningInContainer;

    /** 是否启用性能监控 */
    @JsonProperty("monitor_enabled")
    private final boolean monitorEnabled;

    /** CPU 告警阈值 */
    @JsonProperty("monitor_cpu_threshold")
    private final int monitorCpuThreshold;

    /** 内存告警阈值 */
    @JsonProperty("monitor_memory_threshold")
    private final int monitorMemoryThreshold;

    /** 磁盘告警阈值 */
    @JsonProperty("monitor_disk_threshold")
    private final int monitorDiskThreshold;

    public PerformanceConfigView(boolean diskCacheEnabled,
                                 int diskCacheThresholdMb,
                                 int diskCacheMaxSizeMb,
                                 String diskCachePath,
                                 boolean runningInContainer,
                                 boolean monitorEnabled,
                                 int monitorCpuThreshold,
                                 int monitorMemoryThreshold,
                                 int monitorDiskThreshold) {
        this.diskCacheEnabled = diskCacheEnabled;
        this.diskCacheThresholdMb = diskCacheThresholdMb;
        this.diskCacheMaxSizeMb = diskCacheMaxSizeMb;
        this.diskCachePath = diskCachePath;
        this.runningInContainer = runningInContainer;
        this.monitorEnabled = monitorEnabled;
        this.monitorCpuThreshold = monitorCpuThreshold;
        this.monitorMemoryThreshold = monitorMemoryThreshold;
        this.monitorDiskThreshold = monitorDiskThreshold;
    }

    public boolean isDiskCacheEnabled() {
        return diskCacheEnabled;
    }

    public int getDiskCacheThresholdMb() {
        return diskCacheThresholdMb;
    }

    public int getDiskCacheMaxSizeMb() {
        return diskCacheMaxSizeMb;
    }

    public String getDiskCachePath() {
        return diskCachePath;
    }

    public boolean isRunningInContainer() {
        return runningInContainer;
    }

    public boolean isMonitorEnabled() {
        return monitorEnabled;
    }

    public int getMonitorCpuThreshold() {
        return monitorCpuThreshold;
    }

    public int getMonitorMemoryThreshold() {
        return monitorMemoryThreshold;
    }

    public int getMonitorDiskThreshold() {
        return monitorDiskThreshold;
    }
}
