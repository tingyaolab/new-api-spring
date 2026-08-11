package com.tingyao.ai.newapi.web.dto.model.sync;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** 单个模型的上游覆盖选择。 */
@Getter
@Setter
public class ModelSyncOverwriteRequest {

    /** 模型名称。 */
    private String modelName;

    /** 允许覆盖的字段名。 */
    private List<String> fields;
}
