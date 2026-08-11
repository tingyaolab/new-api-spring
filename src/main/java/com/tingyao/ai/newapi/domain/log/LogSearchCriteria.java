package com.tingyao.ai.newapi.domain.log;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LogSearchCriteria {

    /** 用户视角强制过滤 */
    private Integer userId;
    private Integer logType;
    private Long startTimestamp;
    private Long endTimestamp;
    private String modelName;
    private String modelNamePattern;
    private String username;
    private String usernamePattern;
    private String tokenName;
    private Integer channelId;
    private String logGroup;
    private String requestId;
    private String upstreamRequestId;
}
