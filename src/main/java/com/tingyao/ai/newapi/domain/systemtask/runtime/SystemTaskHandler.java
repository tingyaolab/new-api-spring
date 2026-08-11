package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
public interface SystemTaskHandler {

    String type();

    void run(SystemTaskExecutionContext context, SystemTask task, String runnerId);
}
