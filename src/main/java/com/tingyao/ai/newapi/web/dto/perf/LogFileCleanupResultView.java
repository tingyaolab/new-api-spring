package com.tingyao.ai.newapi.web.dto.perf;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class LogFileCleanupResultView {

    /** 删除数量 */
    @JsonProperty("deleted_count")
    private final int deletedCount;

    @JsonProperty("freed_bytes")
    private final long freedBytes;

    /** 失败文件 */
    @JsonProperty("failed_files")
    private final List<String> failedFiles;

    public LogFileCleanupResultView(int deletedCount, long freedBytes, List<String> failedFiles) {
        this.deletedCount = deletedCount;
        this.freedBytes = freedBytes;
        this.failedFiles = failedFiles;
    }

    public int getDeletedCount() {
        return deletedCount;
    }

    public long getFreedBytes() {
        return freedBytes;
    }

    public List<String> getFailedFiles() {
        return failedFiles;
    }
}
