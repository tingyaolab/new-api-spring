package com.tingyao.ai.newapi.common.error;

import com.tingyao.ai.newapi.bootstrap.init.lifecycle.StartupStage;
public class StartupException extends RuntimeException {

    private final StartupStage startupStage;

    public StartupException(StartupStage startupStage, Throwable cause) {
        super("Runtime startup failed at stage " + startupStage.name(), cause);
        this.startupStage = startupStage;
    }

    public StartupStage getStartupStage() {
        return startupStage;
    }
}
