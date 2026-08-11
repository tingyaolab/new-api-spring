package com.tingyao.ai.newapi.domain.systemtask.model;

public class SystemTaskEnqueueResult {

    private final SystemTask task;
    private final boolean created;

    public SystemTaskEnqueueResult(SystemTask task, boolean created) {
        this.task = task;
        this.created = created;
    }

    public SystemTask getTask() {
        return task;
    }

    public boolean isCreated() {
        return created;
    }
}
