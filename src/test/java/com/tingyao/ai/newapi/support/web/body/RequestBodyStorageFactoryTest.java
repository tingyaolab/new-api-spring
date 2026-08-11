package com.tingyao.ai.newapi.support.web.body;

import com.tingyao.ai.newapi.support.web.body.model.BodyStorageConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RequestBodyStorageFactoryTest {

    @TempDir
    Path tempDir;

    @Test
    void storesSmallBodyInMemoryAndReleasesMetricsOnce() throws Exception {
        TestFixture fixture = fixture(true, 8L, 64L);
        byte[] body = "small".getBytes();

        RequestBodyStorage storage = fixture.factory.create(
                new ByteArrayInputStream(body), body.length, 100L);

        assertThat(storage.isDisk()).isFalse();
        assertThat(storage.openStream().readAllBytes()).isEqualTo(body);
        assertThat(storage.openStream().readAllBytes()).isEqualTo(body);
        assertThat(fixture.metrics.snapshot().getActiveMemoryBuffers()).isEqualTo(1L);
        storage.close();
        storage.close();
        assertThat(fixture.metrics.snapshot().getActiveMemoryBuffers()).isZero();
    }

    @Test
    void streamsKnownLargeBodyDirectlyToDiskAndDeletesItOnClose() throws Exception {
        TestFixture fixture = fixture(true, 4L, 64L);
        byte[] body = "large-body".getBytes();

        RequestBodyStorage storage = fixture.factory.create(
                new ByteArrayInputStream(body), body.length, 100L);
        Path cacheFile = ((DiskRequestBodyStorage) storage).getFile();

        assertThat(storage.isDisk()).isTrue();
        assertThat(storage.openStream().readAllBytes()).isEqualTo(body);
        assertThat(storage.openStream().readAllBytes()).isEqualTo(body);
        assertThat(fixture.metrics.snapshot().getCurrentDiskUsageBytes()).isEqualTo(body.length);
        assertThat(cacheFile).exists();
        storage.close();
        assertThat(cacheFile).doesNotExist();
        assertThat(fixture.metrics.snapshot().getCurrentDiskUsageBytes()).isZero();
    }

    @Test
    void spillsUnknownLengthBodyToDiskWithoutPrebufferingWholeBody() throws Exception {
        TestFixture fixture = fixture(true, 4L, 64L);
        byte[] body = "decoded-body".getBytes();

        RequestBodyStorage storage = fixture.factory.create(
                new ByteArrayInputStream(body), -1L, 100L);

        assertThat(storage.isDisk()).isTrue();
        assertThat(storage.readAllBytes()).isEqualTo(body);
        assertThat(fixture.metrics.snapshot().getActiveDiskFiles()).isEqualTo(1L);
        storage.close();
    }

    @Test
    void fallsBackToMemoryWhenDiskCapacityCannotFitBody() throws Exception {
        TestFixture fixture = fixture(true, 4L, 6L);
        byte[] body = "too-large-for-cache".getBytes();

        RequestBodyStorage storage = fixture.factory.create(
                new ByteArrayInputStream(body), -1L, 100L);

        assertThat(storage.isDisk()).isFalse();
        assertThat(storage.readAllBytes()).isEqualTo(body);
        assertThat(fixture.metrics.snapshot().getCurrentDiskUsageBytes()).isZero();
        storage.close();
    }

    @Test
    void preventsActiveDiskStoragesFromExceedingSharedCapacity() throws Exception {
        TestFixture fixture = fixture(true, 4L, 12L);
        byte[] body = "ten-bytes!".getBytes();

        RequestBodyStorage first = fixture.factory.create(
                new ByteArrayInputStream(body), body.length, 100L);
        RequestBodyStorage second = fixture.factory.create(
                new ByteArrayInputStream(body), body.length, 100L);

        assertThat(first.isDisk()).isTrue();
        assertThat(second.isDisk()).isFalse();
        assertThat(fixture.metrics.snapshot().getCurrentDiskUsageBytes()).isEqualTo(body.length);
        first.close();
        RequestBodyStorage third = fixture.factory.create(
                new ByteArrayInputStream(body), body.length, 100L);
        assertThat(third.isDisk()).isTrue();
        second.close();
        third.close();
    }

    @Test
    void removesPartialDiskFileWhenBodyExceedsRequestLimit() {
        TestFixture fixture = fixture(true, 4L, 64L);
        byte[] body = "body-over-limit".getBytes();

        assertThatThrownBy(() -> fixture.factory.create(
                new ByteArrayInputStream(body), -1L, 5L))
                .isInstanceOf(RequestBodyTooLargeException.class);
        assertThat(fixture.metrics.snapshot().getCurrentDiskUsageBytes()).isZero();
        assertThat(fixture.configuration.getCacheDirectory())
                .satisfies(path -> assertThat(countFiles(path)).isZero());
    }

    private TestFixture fixture(boolean enabled, long threshold, long maxBytes) {
        Path cacheDirectory = tempDir.resolve("new-api-body-cache");
        BodyStorageConfiguration configuration = new BodyStorageConfiguration(
                enabled, threshold, maxBytes, tempDir.toString(), cacheDirectory);
        BodyStorageOptions options = mock(BodyStorageOptions.class);
        when(options.resolve()).thenReturn(configuration);
        BodyStorageMetrics metrics = new BodyStorageMetrics();
        BodyStorageCacheManager cacheManager = new BodyStorageCacheManager(options, Clock.systemUTC());
        RequestBodyStorageFactory factory = new RequestBodyStorageFactory(options, metrics, cacheManager);
        return new TestFixture(configuration, metrics, factory);
    }

    private long countFiles(Path directory) {
        if (!Files.exists(directory)) {
            return 0L;
        }
        try (java.util.stream.Stream<Path> paths = Files.list(directory)) {
            return paths.count();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private static class TestFixture {

        private final BodyStorageConfiguration configuration;
        private final BodyStorageMetrics metrics;
        private final RequestBodyStorageFactory factory;

        private TestFixture(BodyStorageConfiguration configuration,
                            BodyStorageMetrics metrics,
                            RequestBodyStorageFactory factory) {
            this.configuration = configuration;
            this.metrics = metrics;
            this.factory = factory;
        }
    }
}
