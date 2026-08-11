package com.tingyao.ai.newapi.web.dto.perf;

import java.util.List;

public class PerfSummaryAllView {

    private final List<PerfModelSummaryView> models;

    public PerfSummaryAllView(List<PerfModelSummaryView> models) {
        this.models = models;
    }

    public List<PerfModelSummaryView> getModels() {
        return models;
    }
}
