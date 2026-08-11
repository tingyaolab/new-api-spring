package com.tingyao.ai.newapi.domain.model.sync;

import lombok.Getter;

/** 官方模型元数据的最小字段映射。 */
@Getter
class UpstreamModel {

    private final String modelName;
    private final String description;
    private final String icon;
    private final String tags;
    private final String vendorName;
    private final Integer nameRule;
    private final Integer status;

    UpstreamModel(String modelName, String description, String icon, String tags,
                  String vendorName, Integer nameRule, Integer status) {
        this.modelName = modelName;
        this.description = description;
        this.icon = icon;
        this.tags = tags;
        this.vendorName = vendorName;
        this.nameRule = nameRule;
        this.status = status;
    }
}
