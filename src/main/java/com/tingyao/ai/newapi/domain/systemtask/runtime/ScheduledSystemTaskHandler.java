package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import java.time.Duration;
public interface ScheduledSystemTaskHandler extends SystemTaskHandler {

    boolean enabled();

    Duration interval();

    Object newPayload();
}
