package com.tingyao.ai.newapi.web.controller.task;

import com.tingyao.ai.newapi.domain.task.TaskQueryCriteria;

public class TaskQueryRequest {

    private Integer p;
    private Integer pageSize;
    private String platform;
    private String taskId;
    private String status;
    private String action;
    private Integer channelId;
    private Long startTimestamp;
    private Long endTimestamp;

    public TaskQueryCriteria toCriteria() {
        TaskQueryCriteria criteria = new TaskQueryCriteria();
        criteria.setPage(p);
        criteria.setPageSize(pageSize);
        criteria.setPlatform(platform);
        criteria.setTaskId(taskId);
        criteria.setStatus(status);
        criteria.setAction(action);
        criteria.setChannelId(channelId);
        criteria.setStartTimestamp(startTimestamp);
        criteria.setEndTimestamp(endTimestamp);
        return criteria;
    }

    public Integer getP() {
        return p;
    }

    public void setP(Integer p) {
        this.p = p;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public void setPage_size(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public void setTask_id(String taskId) {
        this.taskId = taskId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public Integer getChannelId() {
        return channelId;
    }

    public void setChannelId(Integer channelId) {
        this.channelId = channelId;
    }

    public void setChannel_id(Integer channelId) {
        this.channelId = channelId;
    }

    public Long getStartTimestamp() {
        return startTimestamp;
    }

    public void setStartTimestamp(Long startTimestamp) {
        this.startTimestamp = startTimestamp;
    }

    public void setStart_timestamp(Long startTimestamp) {
        this.startTimestamp = startTimestamp;
    }

    public Long getEndTimestamp() {
        return endTimestamp;
    }

    public void setEndTimestamp(Long endTimestamp) {
        this.endTimestamp = endTimestamp;
    }

    public void setEnd_timestamp(Long endTimestamp) {
        this.endTimestamp = endTimestamp;
    }
}
