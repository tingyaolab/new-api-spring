package com.tingyao.ai.newapi.domain.model.sync;

import lombok.Getter;

/** 模型元数据的单字段差异。 */
@Getter
public class ModelSyncConflictField {

    private final String field;
    private final Object local;
    private final Object upstream;

    public ModelSyncConflictField(String field, Object local, Object upstream) {
        this.field = field;
        this.local = local;
        this.upstream = upstream;
    }
}
