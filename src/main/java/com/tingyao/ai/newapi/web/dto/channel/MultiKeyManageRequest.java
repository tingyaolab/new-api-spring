package com.tingyao.ai.newapi.web.dto.channel;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

/** 多 Key 管理请求。 */
@Getter
@Setter
public class MultiKeyManageRequest {

    /** 渠道 ID */
    @JsonProperty("channel_id")
    private Integer channelId;

    /** 管理动作 */
    private String action;

    /** Key 索引 */
    @JsonProperty("key_index")
    private Integer keyIndex;

    /** 页码 */
    private Integer page;

    /** 每页数量 */
    @JsonProperty("page_size")
    private Integer pageSize;

    /** 状态筛选 */
    private Integer status;
}
