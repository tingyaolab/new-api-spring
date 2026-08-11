package com.tingyao.ai.newapi.domain.model.sync;

import java.util.List;
import lombok.Getter;

/** 上游同步的只读预览结果。 */
@Getter
public class ModelSyncPreviewResult {

    private final List<String> missing;
    private final List<ModelSyncConflict> conflicts;
    private final ModelSyncSource source;

    public ModelSyncPreviewResult(List<String> missing, List<ModelSyncConflict> conflicts, ModelSyncSource source) {
        this.missing = missing;
        this.conflicts = conflicts;
        this.source = source;
    }
}
