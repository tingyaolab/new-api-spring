package com.tingyao.ai.newapi.web.dto.task;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TaskView {

    private Long id;

    @JsonProperty("task_id")
    private String taskId;

    private String platform;

    @JsonProperty("user_id")
    private Integer userId;

    private String group;

    @JsonProperty("channel_id")
    private Integer channelId;

    private Integer quota;

    private String action;

    private String status;

    @JsonProperty("fail_reason")
    private String failReason;

    @JsonProperty("submit_time")
    private Long submitTime;

    @JsonProperty("start_time")
    private Long startTime;

    @JsonProperty("finish_time")
    private Long finishTime;

    private String progress;

    private String properties;

    private String data;
}
