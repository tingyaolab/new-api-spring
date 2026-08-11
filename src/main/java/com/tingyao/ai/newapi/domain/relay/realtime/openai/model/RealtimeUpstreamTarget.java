package com.tingyao.ai.newapi.domain.relay.realtime.openai.model;

import java.net.URI;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 保存一次 Realtime 上游握手所需的地址、认证头和子协议。 */
public class RealtimeUpstreamTarget {

    private final URI uri;
    private final Map<String, String> headers;
    private final List<String> subProtocols;

    public RealtimeUpstreamTarget(URI uri, Map<String, String> headers, List<String> subProtocols) {
        this.uri = uri;
        this.headers = Collections.unmodifiableMap(new LinkedHashMap<>(headers));
        this.subProtocols = List.copyOf(subProtocols);
    }

    public URI getUri() {
        return uri;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public List<String> getSubProtocols() {
        return subProtocols;
    }
}
