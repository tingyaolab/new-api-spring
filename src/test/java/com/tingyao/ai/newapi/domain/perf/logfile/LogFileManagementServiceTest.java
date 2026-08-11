package com.tingyao.ai.newapi.domain.perf.logfile;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.common.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LogFileManagementServiceTest {

    private static final Instant NOW = Instant.parse("2026-07-17T00:00:00Z");

    @TempDir
    Path tempDir;

    @Test
    void listLogFilesFiltersAndSortsByNameDesc() throws Exception {
        Path newer = createLogFile("oneapi-20260717000000.log", 20, NOW);
        createLogFile("oneapi-20260716000000.log", 10, NOW.minusSeconds(3600));
        Files.writeString(tempDir.resolve("other.log"), "ignored");
        Files.createDirectory(tempDir.resolve("oneapi-dir.log"));

        // 仅 oneapi-*.log 文件进入列表
        var result = service(tempDir.toString(), "").listLogFiles();

        assertThat(result.isEnabled()).isTrue();
        assertThat(result.getFileCount()).isEqualTo(2);
        assertThat(result.getTotalSize()).isEqualTo(30L);
        assertThat(result.getFiles()).extracting("name")
                .containsExactly(newer.getFileName().toString(), "oneapi-20260716000000.log");
        assertThat(result.getNewestTime()).isEqualTo(NOW);
        assertThat(result.getOldestTime()).isEqualTo(NOW.minusSeconds(3600));
    }

    @Test
    void listLogFilesReturnsDisabledWhenLogDirMissing() {
        // 空目录配置等价于 Go LogDir 未启用
        var result = service(null, "").listLogFiles();

        assertThat(result.isEnabled()).isFalse();
        assertThat(result.getFileCount()).isZero();
        assertThat(result.getFiles()).isNull();
    }

    @Test
    void cleanupByCountRetainsNewestFilesAndSkipsActiveLog() throws Exception {
        Path newest = createLogFile("oneapi-20260717000000.log", 10, NOW);
        Path activeOld = createLogFile("oneapi-20260716000000.log", 11, NOW.minusSeconds(3600));
        Path deleteOld = createLogFile("oneapi-20260715000000.log", 12, NOW.minusSeconds(7200));

        // 保留最新 1 个且跳过活动日志
        var result = service(tempDir.toString(), activeOld.toString()).cleanupLogFiles("by_count", 1);

        assertThat(result.getDeletedCount()).isEqualTo(1);
        assertThat(result.getFreedBytes()).isEqualTo(12L);
        assertThat(result.getFailedFiles()).isEmpty();
        assertThat(Files.exists(newest)).isTrue();
        assertThat(Files.exists(activeOld)).isTrue();
        assertThat(Files.exists(deleteOld)).isFalse();
    }

    @Test
    void cleanupByDaysDeletesFilesBeforeCutoff() throws Exception {
        Path fresh = createLogFile("oneapi-20260716000000.log", 10, NOW.minus(1, java.time.temporal.ChronoUnit.DAYS));
        Path stale = createLogFile("oneapi-20260710000000.log", 15, NOW.minus(7, java.time.temporal.ChronoUnit.DAYS));

        // 删除 3 天前文件
        var result = service(tempDir.toString(), "").cleanupLogFiles("by_days", 3);

        assertThat(result.getDeletedCount()).isEqualTo(1);
        assertThat(result.getFreedBytes()).isEqualTo(15L);
        assertThat(Files.exists(fresh)).isTrue();
        assertThat(Files.exists(stale)).isFalse();
    }

    @Test
    void cleanupRejectsInvalidModeAndValue() {
        // 参数文案对齐 Go
        assertThatThrownBy(() -> service(tempDir.toString(), "").cleanupLogFiles("bad", 1))
                .isInstanceOf(BusinessException.class)
                .hasMessage("invalid mode, must be by_count or by_days");

        assertThatThrownBy(() -> service(tempDir.toString(), "").cleanupLogFiles("by_count", 0))
                .isInstanceOf(BusinessException.class)
                .hasMessage("invalid value, must be a positive integer");
    }

    private LogFileManagementService service(String logDir, String currentLogPath) {
        NewApiProperties properties = new NewApiProperties();
        properties.getPerformance().setLogDir(logDir);
        properties.getPerformance().setCurrentLogPath(currentLogPath);
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        return new LogFileManagementService(properties, clock);
    }

    private Path createLogFile(String fileName, int size, Instant modTime) throws Exception {
        Path path = tempDir.resolve(fileName);
        Files.writeString(path, "x".repeat(size));
        Files.setLastModifiedTime(path, FileTime.from(modTime));
        return path;
    }
}
