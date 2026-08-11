package com.tingyao.ai.newapi.support.web.body;

import com.tingyao.ai.newapi.support.web.body.model.BodyStorageConfiguration;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** 按配置和实时容量选择内存或磁盘请求体存储。 */
@Component
public class RequestBodyStorageFactory {

    private static final int BUFFER_SIZE = 8 * 1024;

    private final BodyStorageOptions bodyStorageOptions;
    private final BodyStorageMetrics metrics;
    private final BodyStorageCacheManager cacheManager;

    public RequestBodyStorageFactory(BodyStorageOptions bodyStorageOptions,
                                     BodyStorageMetrics metrics,
                                     BodyStorageCacheManager cacheManager) {
        this.bodyStorageOptions = bodyStorageOptions;
        this.metrics = metrics;
        this.cacheManager = cacheManager;
    }

    public RequestBodyStorage create(InputStream source, long contentLength, long maxBytes)
            throws IOException {
        if (source == null) {
            return new MemoryRequestBodyStorage(new byte[0], metrics);
        }
        if (maxBytes < 0L || contentLength > maxBytes) {
            throw new RequestBodyTooLargeException();
        }

        BodyStorageConfiguration configuration = bodyStorageOptions.resolve();
        if (shouldWriteDirectlyToDisk(configuration, contentLength)
                && metrics.tryReserveDisk(contentLength, configuration.getDiskCacheMaxBytes())) {
            return writeDirectlyToDisk(source, contentLength, maxBytes, configuration);
        }
        return readAdaptively(source, maxBytes, configuration);
    }

    public static RequestBodyStorage untrackedMemory(byte[] body) {
        return new MemoryRequestBodyStorage(body, null);
    }

    private boolean shouldWriteDirectlyToDisk(BodyStorageConfiguration configuration, long contentLength) {
        return configuration.isDiskCacheEnabled()
                && contentLength > 0L
                && contentLength >= configuration.getDiskCacheThresholdBytes();
    }

    private RequestBodyStorage writeDirectlyToDisk(InputStream source,
                                                   long reservedBytes,
                                                   long maxBytes,
                                                   BodyStorageConfiguration configuration) throws IOException {
        Path file = null;
        long totalBytes = 0L;
        try {
            file = cacheManager.createBodyFile(configuration);
            try (OutputStream outputStream = openOutput(file)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int readBytes;
                while ((readBytes = source.read(buffer)) != -1) {
                    long nextTotal = totalBytes + readBytes;
                    ensureWithinLimit(nextTotal, maxBytes);
                    if (nextTotal > reservedBytes
                            && !metrics.tryReserveDisk(nextTotal - reservedBytes,
                            configuration.getDiskCacheMaxBytes())) {
                        throw new RequestBodyStorageException("Body cache capacity was exhausted while writing");
                    }
                    if (nextTotal > reservedBytes) {
                        reservedBytes = nextTotal;
                    }
                    outputStream.write(buffer, 0, readBytes);
                    totalBytes = nextTotal;
                }
            }
            if (reservedBytes > totalBytes) {
                metrics.releaseDiskReservation(reservedBytes - totalBytes);
            }
            return new DiskRequestBodyStorage(
                    file, configuration.getCacheDirectory(), totalBytes, metrics, cacheManager);
        } catch (RequestBodyTooLargeException | RequestBodyStorageException exception) {
            cleanupFailedDiskWrite(file, configuration, reservedBytes);
            throw exception;
        } catch (IOException exception) {
            cleanupFailedDiskWrite(file, configuration, reservedBytes);
            throw new RequestBodyStorageException("Failed to create disk request body storage", exception);
        }
    }

    private RequestBodyStorage readAdaptively(InputStream source,
                                              long maxBytes,
                                              BodyStorageConfiguration configuration) throws IOException {
        ByteArrayOutputStream memoryOutput = new ByteArrayOutputStream();
        OutputStream diskOutput = null;
        Path diskFile = null;
        long reservedDiskBytes = 0L;
        long totalBytes = 0L;
        boolean diskUnavailable = !configuration.isDiskCacheEnabled();
        byte[] buffer = new byte[BUFFER_SIZE];

        try {
            int readBytes;
            while ((readBytes = source.read(buffer)) != -1) {
                long nextTotal = totalBytes + readBytes;
                ensureWithinLimit(nextTotal, maxBytes);
                if (diskOutput == null && !diskUnavailable
                        && nextTotal >= configuration.getDiskCacheThresholdBytes()) {
                    if (metrics.tryReserveDisk(nextTotal, configuration.getDiskCacheMaxBytes())) {
                        reservedDiskBytes = nextTotal;
                        try {
                            diskFile = cacheManager.createBodyFile(configuration);
                            diskOutput = openOutput(diskFile);
                            memoryOutput.writeTo(diskOutput);
                            // 已落盘的前缀不再保留内存副本。
                            memoryOutput = null;
                        } catch (IOException exception) {
                            closeQuietly(diskOutput);
                            cacheManager.releaseBodyFile(diskFile, configuration.getCacheDirectory());
                            metrics.releaseDiskReservation(reservedDiskBytes);
                            diskOutput = null;
                            diskFile = null;
                            reservedDiskBytes = 0L;
                            diskUnavailable = true;
                        }
                    } else {
                        diskUnavailable = true;
                    }
                }

                if (diskOutput != null) {
                    long additionalBytes = nextTotal - reservedDiskBytes;
                    if (additionalBytes > 0L && !metrics.tryReserveDisk(
                            additionalBytes, configuration.getDiskCacheMaxBytes())) {
                        // 容量被并发请求占用时安全回退内存，不丢失已消费的数据。
                        memoryOutput = restoreDiskPrefix(diskOutput, diskFile, configuration, reservedDiskBytes);
                        diskOutput = null;
                        diskFile = null;
                        reservedDiskBytes = 0L;
                        diskUnavailable = true;
                        memoryOutput.write(buffer, 0, readBytes);
                    } else {
                        reservedDiskBytes = nextTotal;
                        diskOutput.write(buffer, 0, readBytes);
                    }
                } else if (memoryOutput != null) {
                    memoryOutput.write(buffer, 0, readBytes);
                }
                totalBytes = nextTotal;
            }

            if (diskOutput != null) {
                diskOutput.close();
                return new DiskRequestBodyStorage(
                        diskFile, configuration.getCacheDirectory(), totalBytes, metrics, cacheManager);
            }
            return new MemoryRequestBodyStorage(memoryOutput.toByteArray(), metrics);
        } catch (RequestBodyTooLargeException exception) {
            closeQuietly(diskOutput);
            cleanupFailedDiskWrite(diskFile, configuration, reservedDiskBytes);
            throw exception;
        } catch (IOException exception) {
            closeQuietly(diskOutput);
            cleanupFailedDiskWrite(diskFile, configuration, reservedDiskBytes);
            if (exception instanceof RequestBodyStorageException storageException) {
                throw storageException;
            }
            throw new RequestBodyStorageException("Failed to store request body", exception);
        }
    }

    private ByteArrayOutputStream restoreDiskPrefix(OutputStream diskOutput,
                                                     Path diskFile,
                                                     BodyStorageConfiguration configuration,
                                                     long reservedDiskBytes) throws IOException {
        diskOutput.close();
        byte[] prefix = Files.readAllBytes(diskFile);
        ByteArrayOutputStream memoryOutput = new ByteArrayOutputStream(prefix.length + BUFFER_SIZE);
        memoryOutput.write(prefix);
        cacheManager.releaseBodyFile(diskFile, configuration.getCacheDirectory());
        metrics.releaseDiskReservation(reservedDiskBytes);
        return memoryOutput;
    }

    private OutputStream openOutput(Path file) throws IOException {
        return Files.newOutputStream(file, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
    }

    private void ensureWithinLimit(long totalBytes, long maxBytes) throws RequestBodyTooLargeException {
        if (totalBytes > maxBytes) {
            throw new RequestBodyTooLargeException();
        }
    }

    private void cleanupFailedDiskWrite(Path file,
                                        BodyStorageConfiguration configuration,
                                        long reservedBytes) {
        cacheManager.releaseBodyFile(file, configuration.getCacheDirectory());
        metrics.releaseDiskReservation(reservedBytes);
    }

    private void closeQuietly(OutputStream outputStream) {
        if (outputStream == null) {
            return;
        }
        try {
            outputStream.close();
        } catch (IOException ignored) {
            // 原始存储异常优先返回。
        }
    }
}
