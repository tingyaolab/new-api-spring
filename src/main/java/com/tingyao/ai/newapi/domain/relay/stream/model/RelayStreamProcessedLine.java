package com.tingyao.ai.newapi.domain.relay.stream.model;

import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;

/** 单个上游流行的下游写出内容和可选用量快照。 */
public class RelayStreamProcessedLine {

    private final String responseContent;
    private final RelayUsageSnapshot usageSnapshot;

    private RelayStreamProcessedLine(String responseContent, RelayUsageSnapshot usageSnapshot) {
        this.responseContent = responseContent;
        this.usageSnapshot = usageSnapshot;
    }

    public static RelayStreamProcessedLine forward(String responseContent, RelayUsageSnapshot usageSnapshot) {
        return new RelayStreamProcessedLine(responseContent, usageSnapshot);
    }

    public static RelayStreamProcessedLine suppress() {
        return new RelayStreamProcessedLine(null, null);
    }

    public String getResponseContent() {
        return responseContent;
    }

    public RelayUsageSnapshot getUsageSnapshot() {
        return usageSnapshot;
    }
}
