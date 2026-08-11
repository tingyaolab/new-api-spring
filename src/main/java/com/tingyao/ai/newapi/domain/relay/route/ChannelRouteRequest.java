package com.tingyao.ai.newapi.domain.relay.route;

public class ChannelRouteRequest {

    private final String group;
    private final String modelName;
    private final int retryIndex;
    private final Integer requestedChannelId;
    private final Integer channelType;

    public ChannelRouteRequest(String group,
                               String modelName,
                               int retryIndex,
                               Integer requestedChannelId,
                               Integer channelType) {
        this.group = group;
        this.modelName = modelName;
        this.retryIndex = Math.max(retryIndex, 0);
        this.requestedChannelId = requestedChannelId;
        this.channelType = channelType;
    }

    public static ChannelRouteRequest firstAttempt(String group, String modelName) {
        return new ChannelRouteRequest(group, modelName, 0, null, null);
    }

    public String getGroup() {
        return group;
    }

    public String getModelName() {
        return modelName;
    }

    public int getRetryIndex() {
        return retryIndex;
    }

    public Integer getRequestedChannelId() {
        return requestedChannelId;
    }

    public Integer getChannelType() {
        return channelType;
    }
}
