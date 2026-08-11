package com.tingyao.ai.newapi.web.audit;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.Charset;

/** Captures a bounded response prefix while forwarding bytes to the client. */
public class AdminAuditResponseCapture extends HttpServletResponseWrapper {

    public static final int MAX_CAPTURE_BYTES = 64 * 1024;

    // Keep only the prefix needed to inspect the standard JSON success field.
    private final ByteArrayOutputStream capturedBody = new ByteArrayOutputStream();
    private ServletOutputStream outputStream;
    private PrintWriter writer;

    public AdminAuditResponseCapture(HttpServletResponse response) {
        super(response);
    }

    @Override
    public ServletOutputStream getOutputStream() throws IOException {
        // Servlet responses may use either byte or character output, never both.
        if (writer != null) {
            throw new IllegalStateException("getWriter() has already been called");
        }
        if (outputStream == null) {
            outputStream = new AdminAuditResponseServletOutputStream(super.getOutputStream(), this);
        }
        return outputStream;
    }

    @Override
    public PrintWriter getWriter() throws IOException {
        // Use the response encoding so JSON text remains inspectable after capture.
        if (outputStream != null) {
            throw new IllegalStateException("getOutputStream() has already been called");
        }
        if (writer == null) {
            Charset charset = Charset.forName(getCharacterEncoding());
            writer = new PrintWriter(new OutputStreamWriter(getOutputStream(), charset), false);
        }
        return writer;
    }

    @Override
    public void flushBuffer() throws IOException {
        // Flush the wrapper writer before delegating to the container response.
        if (writer != null) {
            writer.flush();
        }
        super.flushBuffer();
    }

    public byte[] getCapturedBody() {
        // Handler completion can precede the container's final writer flush.
        if (writer != null) {
            writer.flush();
        }
        return capturedBody.toByteArray();
    }

    void capture(int value) {
        if (capturedBody.size() < MAX_CAPTURE_BYTES) {
            capturedBody.write(value);
        }
    }

    void capture(byte[] buffer, int offset, int length) {
        int remaining = MAX_CAPTURE_BYTES - capturedBody.size();
        if (remaining > 0) {
            capturedBody.write(buffer, offset, Math.min(remaining, length));
        }
    }
}
