package com.tingyao.ai.newapi.web.dto.perf;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;

public class LogFilesView {

    /** 日志目录 */
    @JsonProperty("log_dir")
    private final String logDir;
    private final boolean enabled;

    /** 文件数量 */
    @JsonProperty("file_count")
    private final int fileCount;

    @JsonProperty("total_size")
    private final long totalSize;

    @JsonProperty("oldest_time")
    private final Instant oldestTime;

    @JsonProperty("newest_time")
    private final Instant newestTime;

    /** 文件明细 */
    private final List<LogFileInfoView> files;

    public LogFilesView(String logDir,
                        boolean enabled,
                        int fileCount,
                        long totalSize,
                        Instant oldestTime,
                        Instant newestTime,
                        List<LogFileInfoView> files) {
        this.logDir = logDir;
        this.enabled = enabled;
        this.fileCount = fileCount;
        this.totalSize = totalSize;
        this.oldestTime = oldestTime;
        this.newestTime = newestTime;
        this.files = files;
    }

    public String getLogDir() {
        return logDir;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getFileCount() {
        return fileCount;
    }

    public long getTotalSize() {
        return totalSize;
    }

    public Instant getOldestTime() {
        return oldestTime;
    }

    public Instant getNewestTime() {
        return newestTime;
    }

    public List<LogFileInfoView> getFiles() {
        return files;
    }
}
