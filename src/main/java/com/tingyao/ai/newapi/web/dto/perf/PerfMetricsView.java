package com.tingyao.ai.newapi.web.dto.perf;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Go QueryResult 兼容视图
 */
public class PerfMetricsView {

    @JsonProperty("model_name")
    private final String modelName;

    @JsonProperty("series_schema")
    private final String seriesSchema;

    private final List<PerfMetricGroupView> groups;

    public PerfMetricsView(String modelName, String seriesSchema, List<PerfMetricGroupView> groups) {
        this.modelName = modelName;
        this.seriesSchema = seriesSchema;
        this.groups = groups;
    }

    public String getModelName() {
        return modelName;
    }

    public String getSeriesSchema() {
        return seriesSchema;
    }

    public List<PerfMetricGroupView> getGroups() {
        return groups;
    }
}
