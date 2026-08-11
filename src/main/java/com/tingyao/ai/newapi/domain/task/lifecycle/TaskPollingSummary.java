package com.tingyao.ai.newapi.domain.task.lifecycle;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

@Getter
public class TaskPollingSummary {

    @JsonProperty("unfinished_tasks")
    private int unfinishedTasks;

    @JsonProperty("platforms_scanned")
    private int platformsScanned;

    @JsonProperty("timed_out_tasks")
    private int timedOutTasks;

    @JsonProperty("skipped_tasks")
    private int skippedTasks;

    @JsonProperty("failed_tasks")
    private int failedTasks;

    public void setUnfinishedTasks(int unfinishedTasks) {
        this.unfinishedTasks = unfinishedTasks;
    }

    public void increasePlatformsScanned() {
        platformsScanned++;
    }

    public void increaseTimedOutTasks() {
        timedOutTasks++;
    }

    public void increaseSkippedTasks() {
        skippedTasks++;
    }

    public void increaseFailedTasks() {
        failedTasks++;
    }
}
