package com.tingyao.ai.newapi.support.web.body;

import java.io.IOException;
import java.io.InputStream;

/** 支持重复读取的请求体存储。 */
public interface RequestBodyStorage extends AutoCloseable {

    InputStream openStream() throws IOException;

    byte[] readAllBytes() throws IOException;

    long size();

    boolean isDisk();

    @Override
    void close();
}
