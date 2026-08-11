package com.tingyao.ai.newapi.domain.setup.model;

/** 首次安装请求的处理结果。 */
public class SetupInitializationResult {

    private final boolean successful;
    private final String message;

    private SetupInitializationResult(boolean successful, String message) {
        this.successful = successful;
        this.message = message;
    }

    public static SetupInitializationResult success() {
        return new SetupInitializationResult(true, "系统初始化成功");
    }

    public static SetupInitializationResult failure(String message) {
        return new SetupInitializationResult(false, message);
    }

    public boolean isSuccessful() {
        return successful;
    }

    public String getMessage() {
        return message;
    }
}
