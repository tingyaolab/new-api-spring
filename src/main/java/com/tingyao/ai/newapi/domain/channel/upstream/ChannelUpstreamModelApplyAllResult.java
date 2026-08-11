package com.tingyao.ai.newapi.domain.channel.upstream;

import java.util.List;

public class ChannelUpstreamModelApplyAllResult {

    private final int processedChannels;
    private final int addedModels;
    private final int removedModels;
    private final List<Integer> failedChannelIds;
    private final List<ChannelUpstreamModelApplyResult> results;

    public ChannelUpstreamModelApplyAllResult(int processedChannels,
                                              int addedModels,
                                              int removedModels,
                                              List<Integer> failedChannelIds,
                                              List<ChannelUpstreamModelApplyResult> results) {
        this.processedChannels = processedChannels;
        this.addedModels = addedModels;
        this.removedModels = removedModels;
        this.failedChannelIds = failedChannelIds == null ? List.of() : List.copyOf(failedChannelIds);
        this.results = results == null ? List.of() : List.copyOf(results);
    }

    public int getProcessedChannels() {
        return processedChannels;
    }

    public int getAddedModels() {
        return addedModels;
    }

    public int getRemovedModels() {
        return removedModels;
    }

    public List<Integer> getFailedChannelIds() {
        return failedChannelIds;
    }

    public List<ChannelUpstreamModelApplyResult> getResults() {
        return results;
    }
}
