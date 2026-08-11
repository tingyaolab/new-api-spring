package com.tingyao.ai.newapi.domain.relay.override;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.Map;

public class RelayOverrideResult {

    private final JsonNode requestBody;
    private final Map<String, String> runtimeHeaders;
    private final boolean runtimeHeadersFinal;

    public RelayOverrideResult(JsonNode requestBody, Map<String, String> runtimeHeaders) {
        this(requestBody, runtimeHeaders, false);
    }

    public RelayOverrideResult(JsonNode requestBody, Map<String, String> runtimeHeaders,
                               boolean runtimeHeadersFinal) {
        this.requestBody = requestBody;
        this.runtimeHeaders = Map.copyOf(new LinkedHashMap<>(runtimeHeaders));
        this.runtimeHeadersFinal = runtimeHeadersFinal;
    }

    public JsonNode getRequestBody() {
        return requestBody;
    }

    public Map<String, String> getRuntimeHeaders() {
        return runtimeHeaders;
    }

    /** true 表示该集合已包含渠道原始 header_override，后续不得再次叠加旧配置。 */
    public boolean isRuntimeHeadersFinal() {
        return runtimeHeadersFinal;
    }
}
