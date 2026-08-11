package com.tingyao.ai.newapi.domain.systemtask.channeltest;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
public class ChannelTestPayload {

    private String mode;

    private boolean notify;

    public ChannelTestPayload() {
    }

    public ChannelTestPayload(String mode, boolean notify) {
        this.mode = mode;
        this.notify = notify;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public boolean isNotify() {
        return notify;
    }

    public void setNotify(boolean notify) {
        this.notify = notify;
    }
}
