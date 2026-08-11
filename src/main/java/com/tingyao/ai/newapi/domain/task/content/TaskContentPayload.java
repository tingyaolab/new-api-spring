package com.tingyao.ai.newapi.domain.task.content;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** 已完成任务的内容载体，支持内存数据与远程响应流。 */
public class TaskContentPayload implements AutoCloseable {

    private final byte[] content;
    private final InputStream inputStream;
    private final AutoCloseable closeable;
    private final String contentType;

    public TaskContentPayload(byte[] content, String contentType) {
        this(content, null, null, contentType);
    }

    public TaskContentPayload(InputStream inputStream, AutoCloseable closeable, String contentType) {
        this(null, inputStream, closeable, contentType);
    }

    private TaskContentPayload(byte[] content, InputStream inputStream, AutoCloseable closeable, String contentType) {
        this.content = content;
        this.inputStream = inputStream;
        this.closeable = closeable;
        this.contentType = contentType;
    }

    public byte[] getContent() {
        return content;
    }

    public String getContentType() {
        return contentType;
    }

    /** 控制器写完后再关闭上游连接，避免提前截断视频流。 */
    public void writeTo(OutputStream outputStream) throws IOException {
        if (content != null) {
            outputStream.write(content);
            return;
        }
        if (inputStream != null) {
            inputStream.transferTo(outputStream);
        }
    }

    @Override
    public void close() throws IOException {
        try {
            if (inputStream != null) {
                inputStream.close();
            }
            if (closeable != null) {
                closeable.close();
            }
        } catch (IOException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IOException("Failed to close task content", exception);
        }
    }
}
