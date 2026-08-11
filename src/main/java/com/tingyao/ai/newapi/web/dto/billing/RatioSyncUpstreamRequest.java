package com.tingyao.ai.newapi.web.dto.billing;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 用户直接指定的上游来源。 */
public class RatioSyncUpstreamRequest {

    /** 前端用于标识来源的 ID。 */
    private Integer id;
    /** 上游展示名称。 */
    private String name;
    /** 上游基础地址。 */
    @JsonProperty("base_url")
    private String baseUrl;
    /** 数据端点或 openrouter 标志。 */
    private String endpoint;

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getEndpoint() { return endpoint; }
    public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
}
