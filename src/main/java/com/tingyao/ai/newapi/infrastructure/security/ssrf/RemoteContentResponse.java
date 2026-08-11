package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;

/** 远程内容响应的受控资源句柄，调用方使用完成后必须关闭。 */
public class RemoteContentResponse implements AutoCloseable {

    private final CloseableHttpResponse response;
    private final Integer statusCode;
    private final String contentType;
    private final InputStream body;
    private final Map<String, String> headers;
    private final AutoCloseable additionalResource;
    private final AtomicBoolean closed = new AtomicBoolean();

    RemoteContentResponse(CloseableHttpResponse response) {
        this(response, null);
    }

    RemoteContentResponse(CloseableHttpResponse response, AutoCloseable additionalResource) {
        this.response = response;
        this.statusCode = null;
        this.contentType = null;
        this.body = null;
        this.headers = Map.of();
        this.additionalResource = additionalResource;
    }

    RemoteContentResponse(int statusCode, String contentType, InputStream body,
                          Map<String, String> headers, AutoCloseable additionalResource) {
        // SOCKS5 响应不依赖 Apache 响应对象，保留同一资源关闭契约。
        this.response = null;
        this.statusCode = statusCode;
        this.contentType = contentType;
        this.body = body;
        this.headers = headers == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(headers));
        this.additionalResource = additionalResource;
    }

    public int getStatusCode() {
        return response == null ? statusCode : response.getCode();
    }

    public String getContentType() {
        if (response == null) {
            return contentType;
        }
        Header header = response.getFirstHeader("Content-Type");
        return header == null ? null : header.getValue();
    }

    public InputStream getBody() throws IOException {
        if (response == null) {
            return body == null ? InputStream.nullInputStream() : body;
        }
        HttpEntity entity = response.getEntity();
        return entity == null ? InputStream.nullInputStream() : entity.getContent();
    }

    /** 返回响应头，供需要条件请求的受保护远程调用读取 ETag 等元数据。 */
    public String getHeaderValue(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        if (response != null) {
            Header header = response.getFirstHeader(name);
            return header == null ? null : header.getValue();
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (name.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    @Override
    public void close() throws IOException {
        // 流和代理连接可能被 StreamingResponseBody 重复关闭。
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        IOException exception = closeBody();
        exception = closeAdditionalResource(exception);
        if (exception != null) {
            throw exception;
        }
    }

    private IOException closeBody() {
        try {
            if (response != null) {
                response.close();
            } else if (body != null) {
                body.close();
            }
            return null;
        } catch (IOException exception) {
            return exception;
        }
    }

    private IOException closeAdditionalResource(IOException previousException) {
        if (additionalResource == null) {
            return previousException;
        }
        try {
            additionalResource.close();
            return previousException;
        } catch (Exception exception) {
            IOException closingException = new IOException("Failed to close remote content resource", exception);
            if (previousException != null) {
                previousException.addSuppressed(closingException);
                return previousException;
            }
            return closingException;
        }
    }
}
