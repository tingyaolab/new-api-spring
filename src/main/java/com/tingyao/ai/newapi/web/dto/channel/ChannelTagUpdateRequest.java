package com.tingyao.ai.newapi.web.dto.channel;

import lombok.Getter;
import lombok.Setter;

/** 单渠道标签更新请求。 */
@Getter
@Setter
public class ChannelTagUpdateRequest {

    /** 渠道 ID */
    private Integer id;

    /** 渠道标签 */
    private String tag;
}
