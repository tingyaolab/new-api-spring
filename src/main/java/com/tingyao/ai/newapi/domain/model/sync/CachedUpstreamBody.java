package com.tingyao.ai.newapi.domain.model.sync;

import lombok.Getter;

/** ETag 条件请求复用的上游响应缓存。 */
@Getter
class CachedUpstreamBody {

    private final String etag;
    private final byte[] body;

    CachedUpstreamBody(String etag, byte[] body) {
        this.etag = etag;
        this.body = body;
    }
}
