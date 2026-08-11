package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import java.util.concurrent.atomic.AtomicBoolean;
public class SystemTaskExecutionContext {

    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    public boolean isCancelled() {
        return cancelled.get();
    }

    public void cancel() {
        cancelled.set(true);
    }
}
