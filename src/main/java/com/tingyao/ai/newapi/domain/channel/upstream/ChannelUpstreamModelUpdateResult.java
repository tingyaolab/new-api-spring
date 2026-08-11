package com.tingyao.ai.newapi.domain.channel.upstream;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;

import java.util.List;

public class ChannelUpstreamModelUpdateResult {

    private final ChannelEntity channel;
    private final List<String> addModels;
    private final List<String> removeModels;
    private final boolean modelsChanged;
    private final int autoAddedModels;
    private final boolean skippedByInterval;
    private final long lastCheckTime;

    public ChannelUpstreamModelUpdateResult(ChannelEntity channel,
                                            List<String> addModels,
                                            List<String> removeModels,
                                            boolean modelsChanged,
                                            int autoAddedModels,
                                            boolean skippedByInterval) {
        this(channel, addModels, removeModels, modelsChanged, autoAddedModels, skippedByInterval, 0L);
    }

    public ChannelUpstreamModelUpdateResult(ChannelEntity channel,
                                            List<String> addModels,
                                            List<String> removeModels,
                                            boolean modelsChanged,
                                            int autoAddedModels,
                                            boolean skippedByInterval,
                                            long lastCheckTime) {
        this.channel = channel;
        this.addModels = addModels == null ? List.of() : List.copyOf(addModels);
        this.removeModels = removeModels == null ? List.of() : List.copyOf(removeModels);
        this.modelsChanged = modelsChanged;
        this.autoAddedModels = autoAddedModels;
        this.skippedByInterval = skippedByInterval;
        this.lastCheckTime = lastCheckTime;
    }

    public ChannelEntity getChannel() {
        return channel;
    }

    public List<String> getAddModels() {
        return addModels;
    }

    public List<String> getRemoveModels() {
        return removeModels;
    }

    public boolean isModelsChanged() {
        return modelsChanged;
    }

    public int getAutoAddedModels() {
        return autoAddedModels;
    }

    public boolean isSkippedByInterval() {
        return skippedByInterval;
    }

    public long getLastCheckTime() {
        return lastCheckTime;
    }

    public int changedModelCount() {
        return addModels.size() + removeModels.size() + autoAddedModels;
    }
}
