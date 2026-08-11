package com.tingyao.ai.newapi.domain.model.sync;

import lombok.Getter;

/** 官方供应商元数据的最小字段映射。 */
@Getter
class UpstreamVendor {

    private final String name;
    private final String description;
    private final String icon;
    private final Integer status;

    UpstreamVendor(String name, String description, String icon, Integer status) {
        this.name = name;
        this.description = description;
        this.icon = icon;
        this.status = status;
    }
}
