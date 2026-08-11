package com.tingyao.ai.newapi.domain.channel.upstream;

import com.fasterxml.jackson.annotation.JsonProperty;

public class ChannelUpstreamModelUpdateSummary {

    @JsonProperty("checked_channels")
    private int checkedChannels;

    @JsonProperty("changed_channels")
    private int changedChannels;

    @JsonProperty("detected_add_models")
    private int detectedAddModels;

    @JsonProperty("detected_remove_models")
    private int detectedRemoveModels;

    @JsonProperty("failed_channels")
    private int failedChannels;

    @JsonProperty("auto_added_models")
    private int autoAddedModels;

    public int getCheckedChannels() {
        return checkedChannels;
    }

    public void increaseCheckedChannels() {
        this.checkedChannels++;
    }

    public int getChangedChannels() {
        return changedChannels;
    }

    public void increaseChangedChannels() {
        this.changedChannels++;
    }

    public int getDetectedAddModels() {
        return detectedAddModels;
    }

    public void addDetectedAddModels(int count) {
        this.detectedAddModels += Math.max(0, count);
    }

    public int getDetectedRemoveModels() {
        return detectedRemoveModels;
    }

    public void addDetectedRemoveModels(int count) {
        this.detectedRemoveModels += Math.max(0, count);
    }

    public int getFailedChannels() {
        return failedChannels;
    }

    public void increaseFailedChannels() {
        this.failedChannels++;
    }

    public int getAutoAddedModels() {
        return autoAddedModels;
    }

    public void addAutoAddedModels(int count) {
        this.autoAddedModels += Math.max(0, count);
    }
}
