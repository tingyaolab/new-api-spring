package com.tingyao.ai.newapi.web.dto.billing;

import java.util.Map;

/** 单模型单字段的上游差异。 */
public class RatioSyncDifferenceView {

    /** 本地当前值。 */
    private final Object current;
    /** 各上游提供的值。 */
    private final Map<String, Object> upstreams;
    /** 各上游值可信度。 */
    private final Map<String, Boolean> confidence;

    public RatioSyncDifferenceView(Object current, Map<String, Object> upstreams, Map<String, Boolean> confidence) {
        this.current = current;
        this.upstreams = upstreams;
        this.confidence = confidence;
    }
    public Object getCurrent() { return current; }
    public Map<String, Object> getUpstreams() { return upstreams; }
    public Map<String, Boolean> getConfidence() { return confidence; }
}
