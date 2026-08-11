package com.tingyao.ai.newapi.domain.log;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LogSearchRequest {

    /** 分页页码 */
    private Integer page;
    private Integer pageSize;
    private Integer logType;
    private Long startTimestamp;
    private Long endTimestamp;
    private String username;
    private String tokenName;
    private String modelName;
    private Integer channelId;
    private String logGroup;
    private String requestId;
    private String upstreamRequestId;
}
