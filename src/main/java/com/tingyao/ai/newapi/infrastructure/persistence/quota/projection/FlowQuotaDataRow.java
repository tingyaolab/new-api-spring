package com.tingyao.ai.newapi.infrastructure.persistence.quota.projection;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class FlowQuotaDataRow {

    /** 用户 ID */
    private Integer userId;
    private String username;
    private String nodeName;
    private Integer tokenId;
    private String tokenName;
    private String useGroup;
    private Integer channelId;
    private String channelName;
    private String modelName;
    private Integer tokenUsed;
    private Integer count;
    private Integer quota;
}
