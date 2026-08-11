package com.tingyao.ai.newapi.web.dto.billing;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 可同步渠道的安全展示字段。 */
public class RatioSyncChannelView {

    /** 渠道 ID。 */
    private final int id;
    /** 渠道名称。 */
    private final String name;
    /** 上游基础地址。 */
    @JsonProperty("base_url")
    private final String baseUrl;
    /** 渠道状态。 */
    private final int status;
    /** 渠道类型。 */
    private final int type;

    public RatioSyncChannelView(int id, String name, String baseUrl, int status, int type) {
        this.id = id;
        this.name = name;
        this.baseUrl = baseUrl;
        this.status = status;
        this.type = type;
    }
    public int getId() { return id; }
    public String getName() { return name; }
    public String getBaseUrl() { return baseUrl; }
    public int getStatus() { return status; }
    public int getType() { return type; }
}
