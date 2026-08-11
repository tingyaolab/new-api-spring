package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
public class SystemTaskProgress {

    private int total;
    private int processed;
    private int progress;

    public SystemTaskProgress() {
    }

    public SystemTaskProgress(int total, int processed, int progress) {
        this.total = total;
        this.processed = processed;
        this.progress = progress;
    }

    public int getTotal() {
        return total;
    }

    public void setTotal(int total) {
        this.total = total;
    }

    public int getProcessed() {
        return processed;
    }

    public void setProcessed(int processed) {
        this.processed = processed;
    }

    public int getProgress() {
        return progress;
    }

    public void setProgress(int progress) {
        this.progress = progress;
    }
}
