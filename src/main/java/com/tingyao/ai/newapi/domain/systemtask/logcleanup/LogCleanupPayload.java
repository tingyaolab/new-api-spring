package com.tingyao.ai.newapi.domain.systemtask.logcleanup;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
public class LogCleanupPayload {

    public static final int DEFAULT_BATCH_SIZE = 100;

    @JsonProperty("target_timestamp")
    private long targetTimestamp;

    @JsonProperty("batch_size")
    private int batchSize;

    public LogCleanupPayload() {
    }

    public LogCleanupPayload(long targetTimestamp, int batchSize) {
        this.targetTimestamp = targetTimestamp;
        this.batchSize = batchSize;
    }

    public long getTargetTimestamp() {
        return targetTimestamp;
    }

    public void setTargetTimestamp(long targetTimestamp) {
        this.targetTimestamp = targetTimestamp;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }
}
