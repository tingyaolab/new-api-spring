package com.tingyao.ai.newapi.domain.systemtask.model;

import com.tingyao.ai.newapi.infrastructure.persistence.systemtask.entity.SystemTaskEntity;
public class SystemTask {

    private final Long id;
    private final String taskId;
    private final String type;
    private final String status;
    private final String activeKey;
    private final String payload;
    private final String state;
    private final String result;
    private final String error;
    private final String lockedBy;
    private final Long createdAt;
    private final Long updatedAt;

    public SystemTask(SystemTaskEntity entity) {
        this.id = entity.getId();
        this.taskId = entity.getTaskId();
        this.type = entity.getType();
        this.status = entity.getStatus();
        this.activeKey = entity.getActiveKey();
        this.payload = entity.getPayload();
        this.state = entity.getState();
        this.result = entity.getResult();
        this.error = entity.getError();
        this.lockedBy = entity.getLockedBy();
        this.createdAt = entity.getCreatedAt();
        this.updatedAt = entity.getUpdatedAt();
    }

    public Long getId() {
        return id;
    }

    public String getTaskId() {
        return taskId;
    }

    public String getType() {
        return type;
    }

    public String getStatus() {
        return status;
    }

    public String getActiveKey() {
        return activeKey;
    }

    public String getPayload() {
        return payload;
    }

    public String getState() {
        return state;
    }

    public String getResult() {
        return result;
    }

    public String getError() {
        return error;
    }

    public String getLockedBy() {
        return lockedBy;
    }

    public Long getCreatedAt() {
        return createdAt;
    }

    public Long getUpdatedAt() {
        return updatedAt;
    }
}
