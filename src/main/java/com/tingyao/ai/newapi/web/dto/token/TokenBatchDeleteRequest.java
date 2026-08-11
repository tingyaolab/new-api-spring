package com.tingyao.ai.newapi.web.dto.token;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public class TokenBatchDeleteRequest {

    @NotEmpty(message = "ids must not be empty")
    private List<Integer> ids;

    public List<Integer> getIds() {
        return ids;
    }

    public void setIds(List<Integer> ids) {
        this.ids = ids;
    }
}
