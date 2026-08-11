package com.tingyao.ai.newapi.web.dto.channel;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

/** Ollama 模型管理请求。 */
@Getter
@Setter
public class OllamaModelOperationRequest {

    /** Ollama 渠道 ID */
    @JsonProperty("channel_id")
    private Integer channelId;

    /** 模型名称及标签 */
    @JsonProperty("model_name")
    private String modelName;
}
