package com.tingyao.ai.newapi.bootstrap.init.lifecycle;

public class SetupStateSnapshot {

    private final boolean setupRecordExists;
    private final boolean rootUserExists;

    public SetupStateSnapshot(boolean setupRecordExists, boolean rootUserExists) {
        this.setupRecordExists = setupRecordExists;
        this.rootUserExists = rootUserExists;
    }

    public boolean isSetupRecordExists() {
        return setupRecordExists;
    }

    public boolean isRootUserExists() {
        return rootUserExists;
    }

    public boolean isInitialized() {
        // Go CheckSetup 以 setup 记录为最终初始化标记。
        return setupRecordExists;
    }
}
