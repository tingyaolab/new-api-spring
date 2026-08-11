package com.tingyao.ai.newapi.support.web.body;

import com.tingyao.ai.newapi.support.web.body.model.BodyStorageConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/** 创建、删除并安全清理请求体缓存文件。 */
@Component
public class BodyStorageCacheManager {

    private static final Logger log = LoggerFactory.getLogger(BodyStorageCacheManager.class);
    private static final String BODY_FILE_PREFIX = "body-";
    private static final String CACHE_FILE_SUFFIX = ".tmp";

    private final BodyStorageOptions bodyStorageOptions;
    private final Clock clock;
    private final Set<Path> activeFiles = ConcurrentHashMap.newKeySet();

    public BodyStorageCacheManager(BodyStorageOptions bodyStorageOptions, Clock clock) {
        this.bodyStorageOptions = bodyStorageOptions;
        this.clock = clock;
    }

    public Path createBodyFile(BodyStorageConfiguration configuration) throws IOException {
        Path cacheDirectory = configuration.getCacheDirectory();
        Files.createDirectories(cacheDirectory);
        if (!Files.isDirectory(cacheDirectory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Body cache path is not a directory");
        }
        Path file = Files.createTempFile(cacheDirectory, BODY_FILE_PREFIX, CACHE_FILE_SUFFIX)
                .toAbsolutePath().normalize();
        ensureBodyCachePath(file, cacheDirectory);
        activeFiles.add(file);
        return file;
    }

    public void releaseBodyFile(Path file, Path cacheDirectory) {
        if (file == null) {
            return;
        }
        Path normalizedFile = file.toAbsolutePath().normalize();
        activeFiles.remove(normalizedFile);
        try {
            ensureBodyCachePath(normalizedFile, cacheDirectory);
            Files.deleteIfExists(normalizedFile);
        } catch (IOException exception) {
            log.warn("Body cache file cleanup failed, fileName={}, reason={}",
                    normalizedFile.getFileName(), exception.getClass().getSimpleName());
        }
    }

    public int cleanupOlderThan(Duration maxAge) throws IOException {
        BodyStorageConfiguration configuration = bodyStorageOptions.resolve();
        Path cacheDirectory = configuration.getCacheDirectory();
        if (!Files.exists(cacheDirectory, LinkOption.NOFOLLOW_LINKS)) {
            return 0;
        }
        if (!Files.isDirectory(cacheDirectory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Body cache path is not a directory");
        }
        Instant cutoff = clock.instant().minus(maxAge);
        int[] deleted = new int[1];
        try (Stream<Path> paths = Files.list(cacheDirectory)) {
            paths.forEach(path -> deleteInactiveBodyFile(path, cacheDirectory, cutoff, deleted));
        }
        return deleted[0];
    }

    private void deleteInactiveBodyFile(Path path, Path cacheDirectory, Instant cutoff, int[] deleted) {
        Path normalizedPath = path.toAbsolutePath().normalize();
        try {
            ensureDirectChild(normalizedPath, cacheDirectory);
            if (activeFiles.contains(normalizedPath)
                    || !Files.isRegularFile(normalizedPath, LinkOption.NOFOLLOW_LINKS)) {
                return;
            }
            Instant modifiedAt = Files.getLastModifiedTime(normalizedPath, LinkOption.NOFOLLOW_LINKS).toInstant();
            if (modifiedAt.isBefore(cutoff) && Files.deleteIfExists(normalizedPath)) {
                deleted[0]++;
            }
        } catch (IOException ignored) {
            // 与 Go 一致，单个不可读文件不阻断其他缓存清理。
        }
    }

    private boolean isBodyCacheFile(Path path) {
        String fileName = path.getFileName().toString();
        return fileName.startsWith(BODY_FILE_PREFIX) && fileName.endsWith(CACHE_FILE_SUFFIX);
    }

    private void ensureBodyCachePath(Path file, Path cacheDirectory) throws IOException {
        ensureDirectChild(file, cacheDirectory);
        if (!isBodyCacheFile(file)) {
            throw new IOException("Body cache file has an invalid name");
        }
    }

    private void ensureDirectChild(Path file, Path cacheDirectory) throws IOException {
        Path normalizedDirectory = cacheDirectory.toAbsolutePath().normalize();
        if (!normalizedDirectory.equals(file.getParent())) {
            throw new IOException("Body cache file escapes managed directory");
        }
    }
}
