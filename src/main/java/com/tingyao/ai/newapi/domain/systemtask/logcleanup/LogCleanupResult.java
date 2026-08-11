package com.tingyao.ai.newapi.domain.systemtask.logcleanup;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
public class LogCleanupResult {

    @JsonProperty("deleted_count")
    private long deletedCount;

    public LogCleanupResult() {
    }

    public LogCleanupResult(long deletedCount) {
        this.deletedCount = deletedCount;
    }

    public long getDeletedCount() {
        return deletedCount;
    }

    public void setDeletedCount(long deletedCount) {
        this.deletedCount = deletedCount;
    }
}
