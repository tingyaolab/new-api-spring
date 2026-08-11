package com.tingyao.ai.newapi.domain.perf.management;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.perf.management.model.SystemPerformanceCheckResult;
import com.tingyao.ai.newapi.support.web.body.BodyStorageCacheManager;
import com.tingyao.ai.newapi.support.web.body.BodyStorageMetrics;
import com.tingyao.ai.newapi.support.web.body.BodyStorageOptions;
import com.tingyao.ai.newapi.support.web.body.model.BodyStorageConfiguration;
import com.tingyao.ai.newapi.support.web.body.model.BodyStorageMetricsSnapshot;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.performance.DiskCacheInfoView;
import com.tingyao.ai.newapi.web.dto.performance.DiskCacheStatsView;
import com.tingyao.ai.newapi.web.dto.performance.DiskSpaceInfoView;
import com.tingyao.ai.newapi.web.dto.performance.PerformanceConfigView;
import com.tingyao.ai.newapi.web.dto.performance.PerformanceMemoryStatsView;
import com.tingyao.ai.newapi.web.dto.performance.PerformanceStatsView;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadMXBean;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Service
public class PerformanceManagementService {

    private static final String MONITOR_ENABLED = "performance_setting.monitor_enabled";
    private static final String MONITOR_CPU_THRESHOLD = "performance_setting.monitor_cpu_threshold";
    private static final String MONITOR_MEMORY_THRESHOLD = "performance_setting.monitor_memory_threshold";
    private static final String MONITOR_DISK_THRESHOLD = "performance_setting.monitor_disk_threshold";
    private static final Duration INACTIVE_CACHE_AGE = Duration.ofMinutes(10);
    private static final long BYTES_PER_MB = 1024L * 1024L;

    private final OptionService optionService;
    private final BodyStorageOptions bodyStorageOptions;
    private final BodyStorageMetrics bodyStorageMetrics;
    private final BodyStorageCacheManager bodyStorageCacheManager;

    public PerformanceManagementService(OptionService optionService,
                                        BodyStorageOptions bodyStorageOptions,
                                        BodyStorageMetrics bodyStorageMetrics,
                                        BodyStorageCacheManager bodyStorageCacheManager) {
        this.optionService = optionService;
        this.bodyStorageOptions = bodyStorageOptions;
        this.bodyStorageMetrics = bodyStorageMetrics;
        this.bodyStorageCacheManager = bodyStorageCacheManager;
    }

    public PerformanceStatsView getStats() {
        BodyStorageConfiguration storageConfiguration = bodyStorageOptions.resolve();
        PerformanceConfigView config = buildConfig(storageConfiguration);
        Path cacheDir = storageConfiguration.getCacheDirectory();
        // Go 统计不创建目录，只扫描当前状态
        DiskCacheInfoView cacheInfo = scanCacheDir(cacheDir);
        DiskCacheStatsView cacheStats = buildCacheStats(storageConfiguration, bodyStorageMetrics.snapshot());
        return new PerformanceStatsView(
                cacheStats,
                buildMemoryStats(),
                cacheInfo,
                buildDiskSpaceInfo(config.getDiskCachePath()),
                config
        );
    }

    /** 按 Go SystemPerformanceCheck 的 CPU、内存、磁盘阈值执行 Relay 断路。 */
    public SystemPerformanceCheckResult checkSystemPerformance() {
        PerformanceConfigView config = buildConfig(bodyStorageOptions.resolve());
        if (!config.isMonitorEnabled()) {
            return SystemPerformanceCheckResult.allowed();
        }
        double cpuUsage = readSystemCpuUsage();
        if (exceeds(cpuUsage, config.getMonitorCpuThreshold())) {
            return SystemPerformanceCheckResult.rejected(
                    "system_cpu_overloaded", cpuUsage, config.getMonitorCpuThreshold());
        }
        double memoryUsage = readSystemMemoryUsage();
        if (exceeds(memoryUsage, config.getMonitorMemoryThreshold())) {
            return SystemPerformanceCheckResult.rejected(
                    "system_memory_overloaded", memoryUsage, config.getMonitorMemoryThreshold());
        }
        double diskUsage = buildDiskSpaceInfo(config.getDiskCachePath()).getUsedPercent();
        if (exceeds(diskUsage, config.getMonitorDiskThreshold())) {
            return SystemPerformanceCheckResult.rejected(
                    "system_disk_overloaded", diskUsage, config.getMonitorDiskThreshold());
        }
        return SystemPerformanceCheckResult.allowed();
    }

    public void clearDiskCache() {
        try {
            bodyStorageCacheManager.cleanupOlderThan(INACTIVE_CACHE_AGE);
        } catch (IOException exception) {
            throw new I18nBusinessException(
                    ErrorCode.SYSTEM_ERROR, I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    public void resetStats() {
        // 对齐 Go：仅重置命中次数
        bodyStorageMetrics.resetHits();
    }

    public void forceGc() {
        // 管理端显式触发 JVM GC
        System.gc();
    }

    private PerformanceConfigView buildConfig(BodyStorageConfiguration storageConfiguration) {
        return new PerformanceConfigView(
                storageConfiguration.isDiskCacheEnabled(),
                toMegabytesInt(storageConfiguration.getDiskCacheThresholdBytes()),
                toMegabytesInt(storageConfiguration.getDiskCacheMaxBytes()),
                storageConfiguration.getConfiguredPath(),
                isRunningInContainer(),
                readBoolean(MONITOR_ENABLED, true),
                readInt(MONITOR_CPU_THRESHOLD, 90),
                readInt(MONITOR_MEMORY_THRESHOLD, 90),
                readInt(MONITOR_DISK_THRESHOLD, 95)
        );
    }

    private DiskCacheStatsView buildCacheStats(BodyStorageConfiguration configuration,
                                               BodyStorageMetricsSnapshot metrics) {
        return new DiskCacheStatsView(
                metrics.getActiveDiskFiles(),
                metrics.getCurrentDiskUsageBytes(),
                metrics.getActiveMemoryBuffers(),
                metrics.getCurrentMemoryUsageBytes(),
                metrics.getDiskCacheHits(),
                metrics.getMemoryCacheHits(),
                configuration.getDiskCacheMaxBytes(),
                configuration.getDiskCacheThresholdBytes()
        );
    }

    private PerformanceMemoryStatsView buildMemoryStats() {
        MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heapUsage = memoryMXBean.getHeapMemoryUsage();
        ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();
        long gcCount = calculateGcCount(ManagementFactory.getGarbageCollectorMXBeans());
        // sys 对齐 Go 字段语义，优先展示 JVM 可用堆上限
        long maxHeap = heapUsage.getMax() < 0 ? heapUsage.getCommitted() : heapUsage.getMax();
        return new PerformanceMemoryStatsView(
                heapUsage.getUsed(),
                heapUsage.getCommitted(),
                maxHeap,
                gcCount,
                threadMXBean.getThreadCount()
        );
    }

    private double readSystemCpuUsage() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (bean instanceof com.sun.management.OperatingSystemMXBean operatingSystemMXBean) {
            return operatingSystemMXBean.getCpuLoad() * 100.0D;
        }
        return -1.0D;
    }

    private double readSystemMemoryUsage() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (bean instanceof com.sun.management.OperatingSystemMXBean operatingSystemMXBean) {
            long total = operatingSystemMXBean.getTotalMemorySize();
            long free = operatingSystemMXBean.getFreeMemorySize();
            if (total > 0L) {
                return Math.max(0L, total - free) * 100.0D / total;
            }
        }
        MemoryUsage heapUsage = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        long max = heapUsage.getMax() < 0L ? heapUsage.getCommitted() : heapUsage.getMax();
        return max > 0L ? heapUsage.getUsed() * 100.0D / max : -1.0D;
    }

    private boolean exceeds(double usage, int threshold) {
        // Go 将浮点使用率转 int 后再比较，保留相同的边界语义。
        return usage >= 0.0D && threshold > 0 && (int) usage > threshold;
    }

    private long calculateGcCount(List<GarbageCollectorMXBean> beans) {
        long total = 0L;
        for (GarbageCollectorMXBean bean : beans) {
            long count = bean.getCollectionCount();
            if (count > 0) {
                total += count;
            }
        }
        return total;
    }

    private DiskCacheInfoView scanCacheDir(Path cacheDir) {
        if (!Files.exists(cacheDir, LinkOption.NOFOLLOW_LINKS)) {
            return new DiskCacheInfoView(cacheDir.toString(), false, 0, 0L);
        }
        if (!Files.isDirectory(cacheDir, LinkOption.NOFOLLOW_LINKS)) {
            return new DiskCacheInfoView(cacheDir.toString(), false, 0, 0L);
        }

        long[] totals = new long[2];
        try (Stream<Path> stream = Files.list(cacheDir)) {
            stream.forEach(path -> collectCacheFile(path, totals));
        } catch (IOException exception) {
            throw new I18nBusinessException(
                    ErrorCode.SYSTEM_ERROR, I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
        return new DiskCacheInfoView(cacheDir.toString(), true, Math.toIntExact(totals[0]), totals[1]);
    }

    private void collectCacheFile(Path path, long[] totals) {
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try {
            totals[0]++;
            totals[1] += Files.size(path);
        } catch (IOException ignored) {
            // Go skips files whose metadata cannot be read
        }
    }

    private DiskSpaceInfoView buildDiskSpaceInfo(String configuredPath) {
        Path diskPath = resolveDiskSpacePath(configuredPath);
        // Go 统计的是缓存基目录所在磁盘
        Path existingPath = nearestExistingPath(diskPath);
        try {
            FileStore fileStore = Files.getFileStore(existingPath);
            long total = fileStore.getTotalSpace();
            long free = fileStore.getUsableSpace();
            long used = Math.max(0L, total - free);
            double usedPercent = total > 0L ? used * 100.0D / total : 0.0D;
            return new DiskSpaceInfoView(total, free, used, usedPercent);
        } catch (IOException exception) {
            return new DiskSpaceInfoView(0L, 0L, 0L, 0.0D);
        }
    }

    private Path resolveDiskSpacePath(String configuredPath) {
        String normalized = configuredPath == null ? "" : configuredPath.trim();
        if (normalized.isEmpty()) {
            return Path.of(System.getProperty("java.io.tmpdir"));
        }
        return Path.of(normalized);
    }

    private Path nearestExistingPath(Path path) {
        Path candidate = path;
        while (candidate != null) {
            if (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
                return candidate;
            }
            candidate = candidate.getParent();
        }
        return Path.of(System.getProperty("user.dir"));
    }

    private boolean readBoolean(String key, boolean defaultValue) {
        return Boolean.parseBoolean(readString(key, Boolean.toString(defaultValue)));
    }

    private int readInt(String key, int defaultValue) {
        String rawValue = readString(key, Integer.toString(defaultValue));
        try {
            return Integer.parseInt(rawValue);
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }

    private String readString(String key, String defaultValue) {
        Optional<String> value = optionService.getValue(key);
        if (value == null || value.isEmpty()) {
            return defaultValue;
        }
        String rawValue = value.get();
        if (rawValue == null || rawValue.trim().isEmpty()) {
            return defaultValue;
        }
        return rawValue.trim();
    }

    private int toMegabytesInt(long value) {
        long megabytes = Math.max(0L, value) / BYTES_PER_MB;
        return (int) Math.min(Integer.MAX_VALUE, megabytes);
    }

    private boolean isRunningInContainer() {
        if (Files.exists(Path.of("/.dockerenv"), LinkOption.NOFOLLOW_LINKS)) {
            return true;
        }
        if (hasContainerEnvironment()) {
            return true;
        }
        return cgroupContainsContainerMarker(Path.of("/proc/1/cgroup"));
    }

    private boolean hasContainerEnvironment() {
        return System.getenv("KUBERNETES_SERVICE_HOST") != null
                || System.getenv("DOCKER_CONTAINER") != null
                || System.getenv("container") != null;
    }

    private boolean cgroupContainsContainerMarker(Path cgroupPath) {
        try {
            String content = Files.readString(cgroupPath);
            return content.contains("docker")
                    || content.contains("containerd")
                    || content.contains("kubepods")
                    || content.contains("/lxc/");
        } catch (IOException exception) {
            return false;
        }
    }
}
