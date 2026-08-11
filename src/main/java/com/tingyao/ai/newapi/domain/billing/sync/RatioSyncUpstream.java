package com.tingyao.ai.newapi.domain.billing.sync;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;

/** 已校验、可执行同步请求的上游信息。 */
public class RatioSyncUpstream {

    private final Integer channelId;
    private final String name;
    private final String baseUrl;
    private final String endpoint;
    private final ChannelEntity channel;

    public RatioSyncUpstream(Integer channelId, String name, String baseUrl, String endpoint, ChannelEntity channel) {
        this.channelId = channelId;
        this.name = name;
        this.baseUrl = baseUrl;
        this.endpoint = endpoint;
        this.channel = channel;
    }
    public Integer getChannelId() { return channelId; }
    public String getName() { return name; }
    public String getBaseUrl() { return baseUrl; }
    public String getEndpoint() { return endpoint; }
    public ChannelEntity getChannel() { return channel; }
}
