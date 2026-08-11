package com.tingyao.ai.newapi.domain.task.refresh;

import com.tingyao.ai.newapi.domain.task.model.TaskInfo;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import lombok.Getter;

@Getter
public class TaskFetchRefreshResult {

    private final TaskEntity task;
    private final byte[] responseBody;
    private final TaskInfo taskInfo;

    private TaskFetchRefreshResult(TaskEntity task, byte[] responseBody, TaskInfo taskInfo) {
        this.task = task;
        this.responseBody = responseBody;
        this.taskInfo = taskInfo;
    }

    public static TaskFetchRefreshResult skipped(TaskEntity task) {
        return new TaskFetchRefreshResult(task, null, null);
    }

    public static TaskFetchRefreshResult refreshed(TaskEntity task, byte[] responseBody) {
        return new TaskFetchRefreshResult(task, responseBody, null);
    }

    public static TaskFetchRefreshResult refreshed(TaskEntity task, byte[] responseBody, TaskInfo taskInfo) {
        return new TaskFetchRefreshResult(task, responseBody, taskInfo);
    }

    public boolean hasRealtimeResponse() {
        return responseBody != null && responseBody.length > 0;
    }
}
