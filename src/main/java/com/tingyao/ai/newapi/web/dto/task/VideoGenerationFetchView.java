package com.tingyao.ai.newapi.web.dto.task;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VideoGenerationFetchView {

    private Object error;

    private String format;

    private Object metadata;

    private String status;

    @JsonProperty("task_id")
    private String taskId;

    private String url;
}
