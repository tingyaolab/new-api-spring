package com.tingyao.ai.newapi.domain.task.model;

import com.tingyao.ai.newapi.domain.task.TaskStatus;

public class TaskInfo {

    private TaskStatus status;
    private String progress;
    private String failReason;
    private String resultUrl;
    private Integer totalTokens;
    private byte[] rawData;
    /** 历史兼容任务失败后不自动退款。 */
    private boolean skipFailureRefund;

    public TaskStatus getStatus() {
        return status;
    }

    public void setStatus(TaskStatus status) {
        this.status = status;
    }

    public String getProgress() {
        return progress;
    }

    public void setProgress(String progress) {
        this.progress = progress;
    }

    public String getFailReason() {
        return failReason;
    }

    public void setFailReason(String failReason) {
        this.failReason = failReason;
    }

    public String getResultUrl() {
        return resultUrl;
    }

    public void setResultUrl(String resultUrl) {
        this.resultUrl = resultUrl;
    }

    public Integer getTotalTokens() {
        return totalTokens;
    }

    public void setTotalTokens(Integer totalTokens) {
        this.totalTokens = totalTokens;
    }

    public byte[] getRawData() {
        return rawData;
    }

    public void setRawData(byte[] rawData) {
        this.rawData = rawData;
    }

    public boolean isSkipFailureRefund() {
        return skipFailureRefund;
    }

    public void setSkipFailureRefund(boolean skipFailureRefund) {
        this.skipFailureRefund = skipFailureRefund;
    }
}
