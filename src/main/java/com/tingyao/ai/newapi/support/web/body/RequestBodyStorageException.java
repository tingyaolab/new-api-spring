package com.tingyao.ai.newapi.support.web.body;

import java.io.IOException;

/** 请求体缓存基础设施失败。 */
public class RequestBodyStorageException extends IOException {

    public RequestBodyStorageException(String message, Throwable cause) {
        super(message, cause);
    }

    public RequestBodyStorageException(String message) {
        super(message);
    }
}
