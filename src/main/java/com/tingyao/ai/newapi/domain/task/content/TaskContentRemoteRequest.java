package com.tingyao.ai.newapi.domain.task.content;

import java.util.LinkedHashMap;
import java.util.Map;

/** 已按渠道语义解析的远程内容请求，不暴露渠道实体给下载层。 */
public class TaskContentRemoteRequest {

    private final String url;
    private final Map<String, String> headers;
    private final String proxy;

    public TaskContentRemoteRequest(String url, Map<String, String> headers) {
        this(url, headers, "");
    }

    public TaskContentRemoteRequest(String url, Map<String, String> headers, String proxy) {
        this.url = url;
        this.headers = headers == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(headers));
        this.proxy = proxy == null ? "" : proxy.trim();
    }

    public String getUrl() {
        return url;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public String getProxy() {
        return proxy;
    }
}
