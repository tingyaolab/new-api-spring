package com.tingyao.ai.newapi.domain.model.sync;

import lombok.Getter;

/** 本次同步实际使用的上游地址。 */
@Getter
public class ModelSyncSource {

    private final String locale;
    private final String modelsUrl;
    private final String vendorsUrl;

    public ModelSyncSource(String locale, String modelsUrl, String vendorsUrl) {
        this.locale = locale;
        this.modelsUrl = modelsUrl;
        this.vendorsUrl = vendorsUrl;
    }
}
