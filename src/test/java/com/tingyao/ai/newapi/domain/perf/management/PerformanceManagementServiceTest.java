package com.tingyao.ai.newapi.domain.perf.management;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.support.web.body.BodyStorageCacheManager;
import com.tingyao.ai.newapi.support.web.body.BodyStorageMetrics;
import com.tingyao.ai.newapi.support.web.body.BodyStorageOptions;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorage;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorageFactory;
import com.tingyao.ai.newapi.web.dto.performance.PerformanceStatsView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PerformanceManagementServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-17T08:00:00Z");

    @TempDir
    Path tempDir;

    @Test
    void getStatsReadsDiskCacheAndPerformanceConfig() throws Exception {
        Path cacheDir = tempDir.resolve("new-api-body-cache");
        Files.createDirectories(cacheDir);
        Files.writeString(cacheDir.resolve("body-a.tmp"), "hello", StandardCharsets.UTF_8);
        Files.writeString(cacheDir.resolve("body-b.tmp"), "world!", StandardCharsets.UTF_8);

        TestFixture fixture = newFixture();

        PerformanceStatsView stats = fixture.service.getStats();

        assertThat(stats.getDiskCacheInfo().isExists()).isTrue();
        assertThat(stats.getDiskCacheInfo().getPath()).isEqualTo(cacheDir.toString());
        assertThat(stats.getDiskCacheInfo().getFileCount()).isEqualTo(2);
        assertThat(stats.getDiskCacheInfo().getTotalSize()).isEqualTo(11L);
        assertThat(stats.getCacheStats().getActiveDiskFiles()).isZero();
        assertThat(stats.getCacheStats().getCurrentDiskUsageBytes()).isZero();
        assertThat(stats.getCacheStats().getDiskCacheMaxBytes()).isEqualTo(64L << 20);
        assertThat(stats.getCacheStats().getDiskCacheThresholdBytes()).isEqualTo(2L << 20);
        assertThat(stats.getConfig().isDiskCacheEnabled()).isTrue();
        assertThat(stats.getConfig().isMonitorEnabled()).isFalse();
        assertThat(stats.getConfig().getMonitorDiskThreshold()).isEqualTo(88);
    }

    @Test
    void clearDiskCacheDeletesOnlyInactiveFiles() throws Exception {
        Path cacheDir = tempDir.resolve("new-api-body-cache");
        Files.createDirectories(cacheDir);
        Path oldFile = cacheDir.resolve("body-old.tmp");
        Path freshFile = cacheDir.resolve("body-fresh.tmp");
        Path nestedDir = cacheDir.resolve("nested");
        Files.writeString(oldFile, "old", StandardCharsets.UTF_8);
        Files.writeString(freshFile, "fresh", StandardCharsets.UTF_8);
        Files.createDirectories(nestedDir);
        Files.setLastModifiedTime(oldFile, FileTime.from(NOW.minusSeconds(11 * 60L)));
        Files.setLastModifiedTime(freshFile, FileTime.from(NOW.minusSeconds(60L)));

        PerformanceManagementService service = newFixture().service;

        // 保留 Go 的 10 分钟保护窗口
        service.clearDiskCache();

        assertThat(oldFile).doesNotExist();
        assertThat(freshFile).exists();
        assertThat(nestedDir).exists();
    }

    @Test
    void resetStatsClearsOnlyHitCounters() throws Exception {
        Path cacheDir = tempDir.resolve("new-api-body-cache");
        Files.createDirectories(cacheDir);
        Files.writeString(cacheDir.resolve("body-a.tmp"), "hello", StandardCharsets.UTF_8);
        TestFixture fixture = newFixture();
        byte[] diskBody = new byte[2 * 1024 * 1024];
        RequestBodyStorage diskStorage = fixture.storageFactory.create(
                new ByteArrayInputStream(diskBody), diskBody.length, diskBody.length);
        RequestBodyStorage memoryStorage = fixture.storageFactory.create(
                new ByteArrayInputStream(new byte[]{1}), 1L, 10L);

        fixture.service.resetStats();
        PerformanceStatsView stats = fixture.service.getStats();

        assertThat(stats.getCacheStats().getDiskCacheHits()).isZero();
        assertThat(stats.getCacheStats().getMemoryCacheHits()).isZero();
        assertThat(stats.getCacheStats().getActiveDiskFiles()).isEqualTo(1L);
        assertThat(stats.getCacheStats().getActiveMemoryBuffers()).isEqualTo(1L);
        diskStorage.close();
        memoryStorage.close();
    }

    private TestFixture newFixture() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("performance_setting.disk_cache_enabled")).thenReturn(Optional.of("true"));
        when(optionService.getValue("performance_setting.disk_cache_threshold_mb")).thenReturn(Optional.of("2"));
        when(optionService.getValue("performance_setting.disk_cache_max_size_mb")).thenReturn(Optional.of("64"));
        when(optionService.getValue("performance_setting.disk_cache_path")).thenReturn(Optional.of(tempDir.toString()));
        when(optionService.getValue("performance_setting.monitor_enabled")).thenReturn(Optional.of("false"));
        when(optionService.getValue("performance_setting.monitor_cpu_threshold")).thenReturn(Optional.of("77"));
        when(optionService.getValue("performance_setting.monitor_memory_threshold")).thenReturn(Optional.of("78"));
        when(optionService.getValue("performance_setting.monitor_disk_threshold")).thenReturn(Optional.of("88"));
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        BodyStorageOptions options = new BodyStorageOptions(optionService);
        BodyStorageMetrics metrics = new BodyStorageMetrics();
        BodyStorageCacheManager cacheManager = new BodyStorageCacheManager(options, clock);
        RequestBodyStorageFactory storageFactory = new RequestBodyStorageFactory(options, metrics, cacheManager);
        PerformanceManagementService service = new PerformanceManagementService(
                optionService, options, metrics, cacheManager);
        return new TestFixture(service, storageFactory);
    }

    private static class TestFixture {

        private final PerformanceManagementService service;
        private final RequestBodyStorageFactory storageFactory;

        private TestFixture(PerformanceManagementService service,
                            RequestBodyStorageFactory storageFactory) {
            this.service = service;
            this.storageFactory = storageFactory;
        }
    }
}
