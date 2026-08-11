package com.tingyao.ai.newapi.domain.systemtask.model;

public final class SystemTaskConstants {

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_RUNNING = "running";
    public static final String STATUS_SUCCEEDED = "succeeded";
    public static final String STATUS_FAILED = "failed";

    public static final String TYPE_LOG_CLEANUP = "log_cleanup";
    public static final String TYPE_CHANNEL_TEST = "channel_test";
    public static final String TYPE_MODEL_UPDATE = "model_update";
    public static final String TYPE_MIDJOURNEY_POLL = "midjourney_poll";
    public static final String TYPE_ASYNC_TASK_POLL = "async_task_poll";

    private SystemTaskConstants() {
    }
}
