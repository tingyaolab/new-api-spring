package com.tingyao.ai.newapi.web.dto.model;

public class BoundChannelView {

    private final String name;
    private final Integer type;

    public BoundChannelView(String name, Integer type) {
        this.name = name;
        this.type = type;
    }

    public String getName() {
        return name;
    }

    public Integer getType() {
        return type;
    }
}
