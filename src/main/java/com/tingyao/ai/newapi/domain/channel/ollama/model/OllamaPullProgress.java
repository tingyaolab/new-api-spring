package com.tingyao.ai.newapi.domain.channel.ollama.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.Setter;

/** Ollama 拉取进度事件。 */
@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
@JsonIgnoreProperties(ignoreUnknown = true)
public class OllamaPullProgress {

    /** 当前拉取状态 */
    private String status;

    /** 镜像摘要 */
    private String digest;

    /** 总下载字节数 */
    private long total;

    /** 已下载字节数 */
    private long completed;
}
