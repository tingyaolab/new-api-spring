package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
public class SystemTaskLockLostException extends RuntimeException {

    public SystemTaskLockLostException(String message) {
        super(message);
    }
}
