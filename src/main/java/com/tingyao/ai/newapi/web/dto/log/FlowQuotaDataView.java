package com.tingyao.ai.newapi.web.dto.log;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

@Getter
public class FlowQuotaDataView {

    @JsonProperty("user_id")
    private final Integer userId;
    private final String username;

    /** Root 可见节点 */
    @JsonProperty("node_name")
    private final String nodeName;

    @JsonProperty("token_id")
    private final Integer tokenId;

    /** 用户侧可见令牌 */
    @JsonProperty("token_name")
    private final String tokenName;

    @JsonProperty("use_group")
    private final String useGroup;

    @JsonProperty("channel_id")
    private final Integer channelId;

    /** 管理侧可见渠道 */
    @JsonProperty("channel_name")
    private final String channelName;

    @JsonProperty("model_name")
    private final String modelName;

    @JsonProperty("token_used")
    private final Integer tokenUsed;

    private final Integer count;
    private final Integer quota;

    public FlowQuotaDataView(Integer userId,
                             String username,
                             String nodeName,
                             Integer tokenId,
                             String tokenName,
                             String useGroup,
                             Integer channelId,
                             String channelName,
                             String modelName,
                             Integer tokenUsed,
                             Integer count,
                             Integer quota) {
        this.userId = userId;
        this.username = username;
        this.nodeName = nodeName;
        this.tokenId = tokenId;
        this.tokenName = tokenName;
        this.useGroup = useGroup;
        this.channelId = channelId;
        this.channelName = channelName;
        this.modelName = modelName;
        this.tokenUsed = tokenUsed;
        this.count = count;
        this.quota = quota;
    }
}
