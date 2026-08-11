package com.tingyao.ai.newapi.support.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorage;
import com.tingyao.ai.newapi.support.web.body.RequestBodyStorageFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** 可重复读取并可幂等清理的请求体。 */
public class StoredRequestBody implements AutoCloseable {

    /** 实际内存或磁盘存储。 */
    private final RequestBodyStorage storage;

    public StoredRequestBody(byte[] bodyBytes) {
        this(RequestBodyStorageFactory.untrackedMemory(bodyBytes));
    }

    public StoredRequestBody(RequestBodyStorage storage) {
        this.storage = storage;
    }

    public byte[] getBodyBytes() {
        try {
            return storage.readAllBytes();
        } catch (IOException exception) {
            throw new I18nBusinessException(
                    ErrorCode.SYSTEM_ERROR, I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
    }

    public InputStream openStream() throws IOException {
        return storage.openStream();
    }

    public long size() {
        return storage.size();
    }

    public boolean isDisk() {
        return storage.isDisk();
    }

    public boolean isEmpty() {
        return storage.size() == 0L;
    }

    /** 直接从底层存储解析 JSON，磁盘请求体不创建完整字节副本。 */
    public JsonNode readJson(ObjectMapper objectMapper) throws IOException {
        try (InputStream inputStream = openStream()) {
            return objectMapper.readTree(inputStream);
        }
    }

    public String asUtf8String() {
        return new String(getBodyBytes(), StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        storage.close();
    }
}
