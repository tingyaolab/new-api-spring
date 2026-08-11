package com.tingyao.ai.newapi.support.web;

import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;

/** 让已在过滤器读取的请求体继续可供 Spring MVC 重复读取。 */
public class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {

    private final StoredRequestBody storedRequestBody;
    private final Set<String> removedHeaders;

    public CachedBodyHttpServletRequest(HttpServletRequest request, byte[] body) {
        this(request, body, Set.of());
    }

    public CachedBodyHttpServletRequest(HttpServletRequest request,
                                        byte[] body,
                                        Set<String> removedHeaders) {
        this(request, new StoredRequestBody(body), removedHeaders);
    }

    public CachedBodyHttpServletRequest(HttpServletRequest request,
                                        StoredRequestBody storedRequestBody,
                                        Set<String> removedHeaders) {
        super(request);
        this.storedRequestBody = storedRequestBody;
        this.removedHeaders = normalizeHeaders(removedHeaders);
    }

    @Override
    public int getContentLength() {
        long size = storedRequestBody.size();
        return size > Integer.MAX_VALUE ? -1 : (int) size;
    }

    @Override
    public long getContentLengthLong() {
        return storedRequestBody.size();
    }

    @Override
    public ServletInputStream getInputStream() throws IOException {
        return new CachedBodyServletInputStream(storedRequestBody.openStream());
    }

    @Override
    public BufferedReader getReader() throws IOException {
        String encoding = getCharacterEncoding();
        Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
        return new BufferedReader(new InputStreamReader(storedRequestBody.openStream(), charset));
    }

    /** 供 BodyStorageService 复用 Filter 创建的同一存储。 */
    StoredRequestBody getStoredRequestBody() {
        return storedRequestBody;
    }

    @Override
    public String getHeader(String name) {
        return isRemoved(name) ? null : super.getHeader(name);
    }

    @Override
    public Enumeration<String> getHeaders(String name) {
        return isRemoved(name) ? Collections.emptyEnumeration() : super.getHeaders(name);
    }

    @Override
    public Enumeration<String> getHeaderNames() {
        Set<String> headerNames = new LinkedHashSet<>();
        Enumeration<String> sourceHeaderNames = super.getHeaderNames();
        while (sourceHeaderNames != null && sourceHeaderNames.hasMoreElements()) {
            String headerName = sourceHeaderNames.nextElement();
            if (!isRemoved(headerName)) {
                headerNames.add(headerName);
            }
        }
        return Collections.enumeration(headerNames);
    }

    private Set<String> normalizeHeaders(Set<String> headers) {
        if (headers == null || headers.isEmpty()) {
            return Set.of();
        }
        Set<String> normalizedHeaders = new LinkedHashSet<>();
        for (String header : headers) {
            if (header != null && !header.isBlank()) {
                normalizedHeaders.add(header.trim().toLowerCase(java.util.Locale.ROOT));
            }
        }
        return Set.copyOf(normalizedHeaders);
    }

    private boolean isRemoved(String headerName) {
        return headerName != null
                && removedHeaders.contains(headerName.trim().toLowerCase(java.util.Locale.ROOT));
    }
}
