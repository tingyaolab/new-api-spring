package com.tingyao.ai.newapi.domain.relay.image.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** OpenAI 图片生成上游请求快照。 */
public class PreparedOpenAiImageRequest {

    private final String url;
    private final String body;
    private final Map<String, String> overrideHeaders;

    public PreparedOpenAiImageRequest(String url, String body, Map<String, String> overrideHeaders) {
        this.url = url;
        this.body = body;
        this.overrideHeaders = Map.copyOf(new LinkedHashMap<>(overrideHeaders));
    }

    public String getUrl() {
        return url;
    }

    public String getBody() {
        return body;
    }

    public Map<String, String> getOverrideHeaders() {
        return overrideHeaders;
    }
}
