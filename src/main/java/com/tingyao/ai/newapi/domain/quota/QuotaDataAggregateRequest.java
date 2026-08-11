package com.tingyao.ai.newapi.domain.quota;

public class QuotaDataAggregateRequest {

    private final Integer userId;
    private final String username;
    private final String modelName;
    private final Integer tokenId;
    private final Integer channelId;
    private final String nodeName;
    private final String useGroup;
    private final int tokenUsed;
    private final int quota;
    private final long createdAt;

    public QuotaDataAggregateRequest(Integer userId,
                                     String username,
                                     String modelName,
                                     Integer tokenId,
                                     Integer channelId,
                                     String nodeName,
                                     String useGroup,
                                     int tokenUsed,
                                     int quota,
                                     long createdAt) {
        this.userId = userId;
        this.username = username;
        this.modelName = modelName;
        this.tokenId = tokenId;
        this.channelId = channelId;
        this.nodeName = nodeName;
        this.useGroup = useGroup;
        this.tokenUsed = tokenUsed;
        this.quota = quota;
        this.createdAt = createdAt;
    }

    public Integer getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getModelName() {
        return modelName;
    }

    public Integer getTokenId() {
        return tokenId;
    }

    public Integer getChannelId() {
        return channelId;
    }

    public String getNodeName() {
        return nodeName;
    }

    public String getUseGroup() {
        return useGroup;
    }

    public int getTokenUsed() {
        return tokenUsed;
    }

    public int getQuota() {
        return quota;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
