package com.tingyao.ai.newapi.support.web.body.model;

import java.nio.file.Path;

/** 单次请求使用的请求体缓存配置快照。 */
public class BodyStorageConfiguration {

    /** 是否启用磁盘缓存。 */
    private final boolean diskCacheEnabled;
    /** 触发磁盘缓存的字节数。 */
    private final long diskCacheThresholdBytes;
    /** 磁盘缓存总容量。 */
    private final long diskCacheMaxBytes;
    /** 管理端保存的基础路径。 */
    private final String configuredPath;
    /** 实际缓存目录。 */
    private final Path cacheDirectory;

    public BodyStorageConfiguration(boolean diskCacheEnabled,
                                    long diskCacheThresholdBytes,
                                    long diskCacheMaxBytes,
                                    String configuredPath,
                                    Path cacheDirectory) {
        this.diskCacheEnabled = diskCacheEnabled;
        this.diskCacheThresholdBytes = diskCacheThresholdBytes;
        this.diskCacheMaxBytes = diskCacheMaxBytes;
        this.configuredPath = configuredPath;
        this.cacheDirectory = cacheDirectory;
    }

    public boolean isDiskCacheEnabled() {
        return diskCacheEnabled;
    }

    public long getDiskCacheThresholdBytes() {
        return diskCacheThresholdBytes;
    }

    public long getDiskCacheMaxBytes() {
        return diskCacheMaxBytes;
    }

    public String getConfiguredPath() {
        return configuredPath;
    }

    public Path getCacheDirectory() {
        return cacheDirectory;
    }
}
