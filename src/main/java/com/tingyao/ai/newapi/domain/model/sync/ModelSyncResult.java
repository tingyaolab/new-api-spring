package com.tingyao.ai.newapi.domain.model.sync;

import java.util.List;
import lombok.Getter;

/** 上游同步的写入统计结果。 */
@Getter
public class ModelSyncResult {

    private final int createdModels;
    private final int createdVendors;
    private final int updatedModels;
    private final List<String> skippedModels;
    private final List<String> createdList;
    private final List<String> updatedList;
    private final ModelSyncSource source;

    public ModelSyncResult(int createdModels, int createdVendors, int updatedModels,
                           List<String> skippedModels, List<String> createdList,
                           List<String> updatedList, ModelSyncSource source) {
        this.createdModels = createdModels;
        this.createdVendors = createdVendors;
        this.updatedModels = updatedModels;
        this.skippedModels = skippedModels;
        this.createdList = createdList;
        this.updatedList = updatedList;
        this.source = source;
    }
}
