package com.tingyao.ai.newapi.support.web.body;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** 临时文件请求体存储。 */
class DiskRequestBodyStorage implements RequestBodyStorage {

    private final Path file;
    private final Path cacheDirectory;
    private final long size;
    private final BodyStorageMetrics metrics;
    private final BodyStorageCacheManager cacheManager;
    private final AtomicBoolean closed = new AtomicBoolean();

    DiskRequestBodyStorage(Path file,
                           Path cacheDirectory,
                           long size,
                           BodyStorageMetrics metrics,
                           BodyStorageCacheManager cacheManager) {
        this.file = file;
        this.cacheDirectory = cacheDirectory;
        this.size = size;
        this.metrics = metrics;
        this.cacheManager = cacheManager;
        metrics.activateDiskStorage();
    }

    @Override
    public InputStream openStream() throws IOException {
        ensureOpen();
        Set<OpenOption> options = Set.of(StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
        SeekableByteChannel channel = Files.newByteChannel(file, options);
        return Channels.newInputStream(channel);
    }

    @Override
    public byte[] readAllBytes() throws IOException {
        try (InputStream inputStream = openStream()) {
            return inputStream.readAllBytes();
        }
    }

    @Override
    public long size() {
        return size;
    }

    @Override
    public boolean isDisk() {
        return true;
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            cacheManager.releaseBodyFile(file, cacheDirectory);
            metrics.releaseDiskStorage(size);
        }
    }

    Path getFile() {
        return file;
    }

    private void ensureOpen() throws IOException {
        if (closed.get()) {
            throw new IOException("Request body storage is closed");
        }
    }
}
