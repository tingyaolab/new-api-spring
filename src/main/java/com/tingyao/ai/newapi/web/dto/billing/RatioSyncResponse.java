package com.tingyao.ai.newapi.web.dto.billing;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/** 同步预览响应。 */
public class RatioSyncResponse {

    /** 模型差异表。 */
    private final Map<String, Map<String, RatioSyncDifferenceView>> differences;
    /** 上游拉取结果。 */
    @JsonProperty("test_results")
    private final List<RatioSyncTestResultView> testResults;

    public RatioSyncResponse(Map<String, Map<String, RatioSyncDifferenceView>> differences,
                             List<RatioSyncTestResultView> testResults) {
        this.differences = differences;
        this.testResults = testResults;
    }
    public Map<String, Map<String, RatioSyncDifferenceView>> getDifferences() { return differences; }
    public List<RatioSyncTestResultView> getTestResults() { return testResults; }
}
