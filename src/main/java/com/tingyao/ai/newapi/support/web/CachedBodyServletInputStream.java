package com.tingyao.ai.newapi.support.web;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;

import java.io.IOException;
import java.io.InputStream;

/** 基于可重放存储的 Servlet 输入流。 */
class CachedBodyServletInputStream extends ServletInputStream {

    private final InputStream inputStream;
    private boolean finished;

    CachedBodyServletInputStream(InputStream inputStream) {
        this.inputStream = inputStream;
    }

    @Override
    public int read() throws IOException {
        int value = inputStream.read();
        if (value < 0) {
            finished = true;
        }
        return value;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int readBytes = inputStream.read(buffer, offset, length);
        if (readBytes < 0) {
            finished = true;
        }
        return readBytes;
    }

    @Override
    public void close() throws IOException {
        finished = true;
        inputStream.close();
    }

    @Override
    public boolean isFinished() {
        return finished;
    }

    @Override
    public boolean isReady() {
        return true;
    }

    @Override
    public void setReadListener(ReadListener readListener) {
        if (readListener == null) {
            return;
        }
        try {
            if (!isFinished()) {
                readListener.onDataAvailable();
            }
            readListener.onAllDataRead();
        } catch (IOException exception) {
            readListener.onError(exception);
        }
    }
}
