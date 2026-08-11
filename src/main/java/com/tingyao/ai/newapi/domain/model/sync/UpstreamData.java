package com.tingyao.ai.newapi.domain.model.sync;

import java.util.List;
import lombok.Getter;

/** 一次并发下载得到的上游元数据。 */
@Getter
class UpstreamData {

    private final List<UpstreamModel> models;
    private final List<UpstreamVendor> vendors;
    private final ModelSyncSource source;

    UpstreamData(List<UpstreamModel> models, List<UpstreamVendor> vendors, ModelSyncSource source) {
        this.models = models;
        this.vendors = vendors;
        this.source = source;
    }
}
