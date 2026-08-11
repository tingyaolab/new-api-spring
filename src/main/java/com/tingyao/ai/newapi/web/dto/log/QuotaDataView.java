package com.tingyao.ai.newapi.web.dto.log;

import com.fasterxml.jackson.annotation.JsonProperty;

public class QuotaDataView {

    private final Integer id;

    @JsonProperty("user_id")
    private final Integer userId;

    private final String username;

    @JsonProperty("model_name")
    private final String modelName;

    @JsonProperty("token_id")
    private final Integer tokenId;

    @JsonProperty("channel_id")
    private final Integer channelId;

    @JsonProperty("node_name")
    private final String nodeName;

    @JsonProperty("use_group")
    private final String useGroup;

    @JsonProperty("token_used")
    private final Integer tokenUsed;

    private final Integer count;
    private final Integer quota;

    @JsonProperty("created_at")
    private final Long createdAt;

    public QuotaDataView(Integer id,
                         Integer userId,
                         String username,
                         String modelName,
                         Integer tokenId,
                         Integer channelId,
                         String nodeName,
                         String useGroup,
                         Integer tokenUsed,
                         Integer count,
                         Integer quota,
                         Long createdAt) {
        this.id = id;
        this.userId = userId;
        this.username = username;
        this.modelName = modelName;
        this.tokenId = tokenId;
        this.channelId = channelId;
        this.nodeName = nodeName;
        this.useGroup = useGroup;
        this.tokenUsed = tokenUsed;
        this.count = count;
        this.quota = quota;
        this.createdAt = createdAt;
    }

    public Integer getId() {
        return id;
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

    public Integer getTokenUsed() {
        return tokenUsed;
    }

    public Integer getCount() {
        return count;
    }

    public Integer getQuota() {
        return quota;
    }

    public Long getCreatedAt() {
        return createdAt;
    }
}
