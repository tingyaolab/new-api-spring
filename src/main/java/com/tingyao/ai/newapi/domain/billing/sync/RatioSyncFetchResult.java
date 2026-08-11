package com.tingyao.ai.newapi.domain.billing.sync;

import java.util.Map;

/** 单上游的同步解析结果。 */
public class RatioSyncFetchResult {

    private final String name;
    private final Map<String, Map<String, Object>> data;
    private final String error;
    private final boolean pricingFormat;

    private RatioSyncFetchResult(String name, Map<String, Map<String, Object>> data, String error, boolean pricingFormat) {
        this.name = name;
        this.data = data;
        this.error = error;
        this.pricingFormat = pricingFormat;
    }
    public static RatioSyncFetchResult success(String name, Map<String, Map<String, Object>> data, boolean pricingFormat) {
        return new RatioSyncFetchResult(name, data, "", pricingFormat);
    }
    public static RatioSyncFetchResult failure(String name, String error) {
        return new RatioSyncFetchResult(name, Map.of(), error, false);
    }
    public String getName() { return name; }
    public Map<String, Map<String, Object>> getData() { return data; }
    public String getError() { return error; }
    public boolean isPricingFormat() { return pricingFormat; }
    public boolean isSuccess() { return error.isEmpty(); }
}
