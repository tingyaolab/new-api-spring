package com.tingyao.ai.newapi.web.dto.performance;

import com.fasterxml.jackson.annotation.JsonProperty;

public class DiskCacheInfoView {

    private final String path;
    private final boolean exists;

    /** 当前普通文件数量 */
    @JsonProperty("file_count")
    private final int fileCount;

    @JsonProperty("total_size")
    private final long totalSize;

    public DiskCacheInfoView(String path, boolean exists, int fileCount, long totalSize) {
        this.path = path;
        this.exists = exists;
        this.fileCount = fileCount;
        this.totalSize = totalSize;
    }

    public String getPath() {
        return path;
    }

    public boolean isExists() {
        return exists;
    }

    public int getFileCount() {
        return fileCount;
    }

    public long getTotalSize() {
        return totalSize;
    }
}
