package com.tingyao.ai.newapi.bootstrap.init.lifecycle;

public interface StartupHook {

    StartupStage stage();

    void run();
}
