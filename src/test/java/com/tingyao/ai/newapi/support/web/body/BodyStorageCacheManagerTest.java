package com.tingyao.ai.newapi.support.web.body;

import com.tingyao.ai.newapi.support.web.body.model.BodyStorageConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BodyStorageCacheManagerTest {

    private static final Instant NOW = Instant.parse("2026-08-09T08:00:00Z");

    @TempDir
    Path tempDir;

    @Test
    void cleanupRemovesOldUnifiedCacheFilesButKeepsFreshActiveAndDirectories() throws Exception {
        BodyStorageOptions options = mock(BodyStorageOptions.class);
        Path cacheDirectory = tempDir.resolve("new-api-body-cache");
        BodyStorageConfiguration configuration = new BodyStorageConfiguration(
                true, 1L, 1024L, tempDir.toString(), cacheDirectory);
        when(options.resolve()).thenReturn(configuration);
        BodyStorageCacheManager manager = new BodyStorageCacheManager(
                options, Clock.fixed(NOW, ZoneOffset.UTC));
        Files.createDirectories(cacheDirectory);
        Path oldFileCache = Files.writeString(cacheDirectory.resolve("file-old.tmp"), "old");
        Path freshBodyCache = Files.writeString(cacheDirectory.resolve("body-fresh.tmp"), "fresh");
        Path activeBodyCache = manager.createBodyFile(configuration);
        Path nestedDirectory = Files.createDirectory(cacheDirectory.resolve("nested"));
        FileTime oldTime = FileTime.from(NOW.minus(Duration.ofMinutes(6)));
        Files.setLastModifiedTime(oldFileCache, oldTime);
        Files.setLastModifiedTime(freshBodyCache, FileTime.from(NOW.minus(Duration.ofMinutes(1))));
        Files.setLastModifiedTime(activeBodyCache, oldTime);

        int deleted = manager.cleanupOlderThan(Duration.ofMinutes(5));

        assertThat(deleted).isEqualTo(1);
        assertThat(oldFileCache).doesNotExist();
        assertThat(freshBodyCache).exists();
        assertThat(activeBodyCache).exists();
        assertThat(nestedDirectory).exists();
        manager.releaseBodyFile(activeBodyCache, cacheDirectory);
    }
}
