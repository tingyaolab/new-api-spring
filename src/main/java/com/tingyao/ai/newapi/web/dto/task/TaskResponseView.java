package com.tingyao.ai.newapi.web.dto.task;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TaskResponseView<T> {

    private String code;
    private String message;
    private T data;

    public static <T> TaskResponseView<T> success(T data) {
        TaskResponseView<T> response = new TaskResponseView<>();
        response.setCode("success");
        response.setMessage("");
        response.setData(data);
        return response;
    }
}
