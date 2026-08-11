package com.tingyao.ai.newapi.support.web.body;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/** 内存请求体存储。 */
class MemoryRequestBodyStorage implements RequestBodyStorage {

    private final byte[] body;
    private final BodyStorageMetrics metrics;
    private final AtomicBoolean closed = new AtomicBoolean();

    MemoryRequestBodyStorage(byte[] body, BodyStorageMetrics metrics) {
        this.body = body == null ? new byte[0] : body;
        this.metrics = metrics;
        if (metrics != null) {
            metrics.activateMemoryStorage(this.body.length);
        }
    }

    @Override
    public InputStream openStream() throws IOException {
        ensureOpen();
        return new ByteArrayInputStream(body);
    }

    @Override
    public byte[] readAllBytes() throws IOException {
        ensureOpen();
        return body;
    }

    @Override
    public long size() {
        return body.length;
    }

    @Override
    public boolean isDisk() {
        return false;
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true) && metrics != null) {
            metrics.releaseMemoryStorage(body.length);
        }
    }

    private void ensureOpen() throws IOException {
        if (closed.get()) {
            throw new IOException("Request body storage is closed");
        }
    }
}
