package com.tingyao.ai.newapi.domain.systemtask.channeltest;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
public class ChannelTestSummary {

    private int tested;
    private int succeeded;
    private int failed;
    private int disabled;
    private int enabled;

    public int getTested() {
        return tested;
    }

    public void setTested(int tested) {
        this.tested = tested;
    }

    public int getSucceeded() {
        return succeeded;
    }

    public void setSucceeded(int succeeded) {
        this.succeeded = succeeded;
    }

    public int getFailed() {
        return failed;
    }

    public void setFailed(int failed) {
        this.failed = failed;
    }

    public int getDisabled() {
        return disabled;
    }

    public void setDisabled(int disabled) {
        this.disabled = disabled;
    }

    public int getEnabled() {
        return enabled;
    }

    public void setEnabled(int enabled) {
        this.enabled = enabled;
    }

    public void increaseTested() {
        this.tested++;
    }

    public void increaseSucceeded() {
        this.succeeded++;
    }

    public void increaseFailed() {
        this.failed++;
    }

    public void increaseDisabled() {
        this.disabled++;
    }

    public void increaseEnabled() {
        this.enabled++;
    }
}
