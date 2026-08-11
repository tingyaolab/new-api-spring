package com.tingyao.ai.newapi.domain.model.sync;

import java.util.List;
import lombok.Getter;

/** 单个模型的上游冲突集合。 */
@Getter
public class ModelSyncConflict {

    private final String modelName;
    private final List<ModelSyncConflictField> fields;

    public ModelSyncConflict(String modelName, List<ModelSyncConflictField> fields) {
        this.modelName = modelName;
        this.fields = fields;
    }
}
