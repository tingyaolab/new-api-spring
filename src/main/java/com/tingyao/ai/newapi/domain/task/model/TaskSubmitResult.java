package com.tingyao.ai.newapi.domain.task.model;

public class TaskSubmitResult {

    private String publicTaskId;
    private String upstreamTaskId;
    private String platform;
    private int quota;
    private byte[] taskData;
    /** 面向客户端的公开提交响应，不能包含上游任务标识。 */
    private byte[] clientResponseBody;

    public String getPublicTaskId() {
        return publicTaskId;
    }

    public void setPublicTaskId(String publicTaskId) {
        this.publicTaskId = publicTaskId;
    }

    public String getUpstreamTaskId() {
        return upstreamTaskId;
    }

    public void setUpstreamTaskId(String upstreamTaskId) {
        this.upstreamTaskId = upstreamTaskId;
    }

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public int getQuota() {
        return quota;
    }

    public void setQuota(int quota) {
        this.quota = quota;
    }

    public byte[] getTaskData() {
        return taskData;
    }

    public void setTaskData(byte[] taskData) {
        this.taskData = taskData;
    }

    public byte[] getClientResponseBody() {
        return clientResponseBody;
    }

    public void setClientResponseBody(byte[] clientResponseBody) {
        this.clientResponseBody = clientResponseBody;
    }
}
