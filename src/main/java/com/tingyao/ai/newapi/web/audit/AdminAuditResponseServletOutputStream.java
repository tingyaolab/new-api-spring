package com.tingyao.ai.newapi.web.audit;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;

import java.io.IOException;

final class AdminAuditResponseServletOutputStream extends ServletOutputStream {

    private final ServletOutputStream delegate;
    private final AdminAuditResponseCapture responseCapture;

    AdminAuditResponseServletOutputStream(ServletOutputStream delegate,
                                          AdminAuditResponseCapture responseCapture) {
        this.delegate = delegate;
        this.responseCapture = responseCapture;
    }

    @Override
    public boolean isReady() {
        return delegate.isReady();
    }

    @Override
    public void setWriteListener(WriteListener writeListener) {
        delegate.setWriteListener(writeListener);
    }

    @Override
    public void write(int value) throws IOException {
        // Forward first so audit capture never delays or replaces the client response.
        delegate.write(value);
        responseCapture.capture(value);
    }

    @Override
    public void write(byte[] buffer, int offset, int length) throws IOException {
        // The capture applies its own 64 KiB upper bound.
        delegate.write(buffer, offset, length);
        responseCapture.capture(buffer, offset, length);
    }
}
