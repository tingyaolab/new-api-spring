package com.tingyao.ai.newapi.domain.task;

public enum TaskStatus {

    NOT_START,
    SUBMITTED,
    QUEUED,
    IN_PROGRESS,
    SUCCESS,
    FAILURE,
    UNKNOWN;

    public boolean isTerminal() {
        return this == SUCCESS || this == FAILURE;
    }

    public String toOpenAiVideoStatus() {
        return switch (this) {
            case SUBMITTED, QUEUED -> "queued";
            case IN_PROGRESS -> "in_progress";
            case SUCCESS -> "completed";
            case FAILURE -> "failed";
            default -> "unknown";
        };
    }
}
