package com.tingyao.ai.newapi.domain.channel.upstream;

import java.util.List;

public class ChannelUpstreamModelSettings {

    private boolean checkEnabled;
    private boolean autoSyncEnabled;
    private long lastCheckTime;
    private List<String> lastDetectedModels = List.of();
    private List<String> lastRemovedModels = List.of();
    private List<String> ignoredModels = List.of();

    public boolean isCheckEnabled() {
        return checkEnabled;
    }

    public void setCheckEnabled(boolean checkEnabled) {
        this.checkEnabled = checkEnabled;
    }

    public boolean isAutoSyncEnabled() {
        return autoSyncEnabled;
    }

    public void setAutoSyncEnabled(boolean autoSyncEnabled) {
        this.autoSyncEnabled = autoSyncEnabled;
    }

    public long getLastCheckTime() {
        return lastCheckTime;
    }

    public void setLastCheckTime(long lastCheckTime) {
        this.lastCheckTime = lastCheckTime;
    }

    public List<String> getLastDetectedModels() {
        return lastDetectedModels;
    }

    public void setLastDetectedModels(List<String> lastDetectedModels) {
        this.lastDetectedModels = lastDetectedModels == null ? List.of() : List.copyOf(lastDetectedModels);
    }

    public List<String> getLastRemovedModels() {
        return lastRemovedModels;
    }

    public void setLastRemovedModels(List<String> lastRemovedModels) {
        this.lastRemovedModels = lastRemovedModels == null ? List.of() : List.copyOf(lastRemovedModels);
    }

    public List<String> getIgnoredModels() {
        return ignoredModels;
    }

    public void setIgnoredModels(List<String> ignoredModels) {
        this.ignoredModels = ignoredModels == null ? List.of() : List.copyOf(ignoredModels);
    }
}
