package com.tingyao.ai.newapi.domain.systemtask.modelupdate;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
public class ModelUpdatePayload {

    private boolean manual;

    public ModelUpdatePayload() {
    }

    public ModelUpdatePayload(boolean manual) {
        this.manual = manual;
    }

    public boolean isManual() {
        return manual;
    }

    public void setManual(boolean manual) {
        this.manual = manual;
    }
}
