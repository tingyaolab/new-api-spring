package com.tingyao.ai.newapi.web.dto.model.sync;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 上游模型同步请求。 */
@Getter
@Setter
public class ModelSyncRequest {

    /** 上游语言标识。 */
    private String locale;

    /** 前端同步来源标识，当前兼容接收。 */
    private String source;

    /** 按字段覆盖的模型列表。 */
    private List<ModelSyncOverwriteRequest> overwrite;
}
