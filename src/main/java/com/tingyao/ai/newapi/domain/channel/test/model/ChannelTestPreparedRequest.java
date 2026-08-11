package com.tingyao.ai.newapi.domain.channel.test.model;

import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 已完成协议转换的渠道测试上游请求。 */
public class ChannelTestPreparedRequest {

    /** 上游请求地址。 */
    private final URI uri;
    /** 已转换的 JSON 请求体。 */
    private final String body;
    /** 渠道协议专属请求头。 */
    private final Map<String, String> headers;

    public ChannelTestPreparedRequest(URI uri, String body, Map<String, String> headers) {
        this.uri = uri;
        this.body = body;
        this.headers = headers == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
    }

    public URI getUri() {
        return uri;
    }

    public String getBody() {
        return body;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }
}
