package com.tingyao.ai.newapi.domain.channel.upstream;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;

import java.util.List;

public class ChannelUpstreamModelApplyResult {

    private final ChannelEntity channel;
    private final List<String> addedModels;
    private final List<String> removedModels;
    private final List<String> ignoredModels;
    private final List<String> remainingModels;
    private final List<String> remainingRemoveModels;
    private final boolean modelsChanged;
    private final JsonNode settings;

    public ChannelUpstreamModelApplyResult(ChannelEntity channel,
                                           List<String> addedModels,
                                           List<String> removedModels,
                                           List<String> ignoredModels,
                                           List<String> remainingModels,
                                           List<String> remainingRemoveModels,
                                           boolean modelsChanged,
                                           JsonNode settings) {
        this.channel = channel;
        this.addedModels = addedModels == null ? List.of() : List.copyOf(addedModels);
        this.removedModels = removedModels == null ? List.of() : List.copyOf(removedModels);
        this.ignoredModels = ignoredModels == null ? List.of() : List.copyOf(ignoredModels);
        this.remainingModels = remainingModels == null ? List.of() : List.copyOf(remainingModels);
        this.remainingRemoveModels = remainingRemoveModels == null ? List.of() : List.copyOf(remainingRemoveModels);
        this.modelsChanged = modelsChanged;
        this.settings = settings;
    }

    public ChannelEntity getChannel() {
        return channel;
    }

    public List<String> getAddedModels() {
        return addedModels;
    }

    public List<String> getRemovedModels() {
        return removedModels;
    }

    public List<String> getIgnoredModels() {
        return ignoredModels;
    }

    public List<String> getRemainingModels() {
        return remainingModels;
    }

    public List<String> getRemainingRemoveModels() {
        return remainingRemoveModels;
    }

    public boolean isModelsChanged() {
        return modelsChanged;
    }

    public JsonNode getSettings() {
        return settings;
    }
}
