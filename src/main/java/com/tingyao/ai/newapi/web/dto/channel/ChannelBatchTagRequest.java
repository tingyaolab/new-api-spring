package com.tingyao.ai.newapi.web.dto.channel;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChannelBatchTagRequest {

    /** 待设置标签的渠道 ID */
    private List<Integer> ids;

    /** 新标签，null 表示清除标签 */
    private String tag;
}
