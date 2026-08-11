package com.tingyao.ai.newapi.web.dto.billing;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** 上游倍率同步请求。 */
public class RatioSyncRequest {

    /** 渠道 ID 列表。 */
    @JsonProperty("channel_ids")
    private List<Integer> channelIds;
    /** 直接指定的上游。 */
    private List<RatioSyncUpstreamRequest> upstreams;
    /** 单个上游超时秒数。 */
    private Integer timeout;

    public List<Integer> getChannelIds() { return channelIds; }
    public void setChannelIds(List<Integer> channelIds) { this.channelIds = channelIds; }
    public List<RatioSyncUpstreamRequest> getUpstreams() { return upstreams; }
    public void setUpstreams(List<RatioSyncUpstreamRequest> upstreams) { this.upstreams = upstreams; }
    public Integer getTimeout() { return timeout; }
    public void setTimeout(Integer timeout) { this.timeout = timeout; }
}
