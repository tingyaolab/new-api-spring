package com.tingyao.ai.newapi.support.web.body;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.web.body.model.BodyStorageConfiguration;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/** 从动态 Option 生成请求体缓存配置快照。 */
@Component
public class BodyStorageOptions {

    /** 请求体磁盘缓存 Option。 */
    private static final String DISK_CACHE_ENABLED = "performance_setting.disk_cache_enabled";
    private static final String DISK_CACHE_THRESHOLD_MB = "performance_setting.disk_cache_threshold_mb";
    private static final String DISK_CACHE_MAX_SIZE_MB = "performance_setting.disk_cache_max_size_mb";
    private static final String DISK_CACHE_PATH = "performance_setting.disk_cache_path";
    private static final String DEFAULT_CACHE_DIR_NAME = "new-api-body-cache";
    private static final long DEFAULT_THRESHOLD_MB = 10L;
    private static final long DEFAULT_MAX_SIZE_MB = 1024L;
    private static final long BYTES_PER_MB = 1024L * 1024L;

    private final OptionService optionService;

    public BodyStorageOptions(OptionService optionService) {
        this.optionService = optionService;
    }

    public BodyStorageConfiguration resolve() {
        boolean enabled = optionService.getValue(DISK_CACHE_ENABLED)
                .map(Boolean::parseBoolean)
                .orElse(false);
        long thresholdMb = readNonNegativeLong(DISK_CACHE_THRESHOLD_MB, DEFAULT_THRESHOLD_MB);
        long maxSizeMb = readNonNegativeLong(DISK_CACHE_MAX_SIZE_MB, DEFAULT_MAX_SIZE_MB);
        String configuredPath = optionService.getValue(DISK_CACHE_PATH).orElse("").trim();
        Path baseDirectory = configuredPath.isEmpty()
                ? Path.of(System.getProperty("java.io.tmpdir"))
                : Path.of(configuredPath);
        Path cacheDirectory = baseDirectory.toAbsolutePath().normalize().resolve(DEFAULT_CACHE_DIR_NAME).normalize();
        return new BodyStorageConfiguration(
                enabled,
                toBytes(thresholdMb),
                toBytes(maxSizeMb),
                configuredPath,
                cacheDirectory
        );
    }

    private long readNonNegativeLong(String key, long defaultValue) {
        return optionService.getValue(key)
                .map(this::parseLong)
                .filter(value -> value >= 0L)
                .orElse(defaultValue);
    }

    private Long parseLong(String value) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private long toBytes(long megabytes) {
        try {
            return Math.multiplyExact(megabytes, BYTES_PER_MB);
        } catch (ArithmeticException exception) {
            return Long.MAX_VALUE;
        }
    }
}
