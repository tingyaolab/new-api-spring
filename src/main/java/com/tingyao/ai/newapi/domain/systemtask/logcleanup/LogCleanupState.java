package com.tingyao.ai.newapi.domain.systemtask.logcleanup;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
public class LogCleanupState {

    private long total;
    private long processed;
    private int progress;
    private long remaining;

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public long getProcessed() {
        return processed;
    }

    public void setProcessed(long processed) {
        this.processed = processed;
    }

    public int getProgress() {
        return progress;
    }

    public void setProgress(int progress) {
        this.progress = progress;
    }

    public long getRemaining() {
        return remaining;
    }

    public void setRemaining(long remaining) {
        this.remaining = remaining;
    }
}
