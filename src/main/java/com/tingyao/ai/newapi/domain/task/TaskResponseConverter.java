package com.tingyao.ai.newapi.domain.task;

import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.web.dto.task.TaskView;
import org.springframework.stereotype.Component;

@Component
public class TaskResponseConverter {

    public TaskView toTaskView(TaskEntity task, boolean adminView) {
        TaskView view = new TaskView();
        view.setId(task.getId());
        view.setTaskId(task.getTaskId());
        view.setPlatform(task.getPlatform());
        view.setUserId(task.getUserId());
        view.setGroup(task.getGroup());
        view.setChannelId(adminView ? task.getChannelId() : null);
        view.setQuota(adminView ? task.getQuota() : null);
        view.setAction(task.getAction());
        view.setStatus(task.getStatus());
        view.setFailReason(task.getFailReason());
        view.setSubmitTime(task.getSubmitTime());
        view.setStartTime(task.getStartTime());
        view.setFinishTime(task.getFinishTime());
        view.setProgress(task.getProgress());
        view.setProperties(task.getProperties());
        view.setData(task.getData());
        return view;
    }
}
