package com.tingyao.ai.newapi.web.dto.channel;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChannelModelFetchRequest {

    /** 渠道类型 */
    private Integer type;

    /** 临时上游密钥 */
    private String key;

    /** 临时基础 URL */
    @JsonProperty("base_url")
    private String baseUrl;
}
