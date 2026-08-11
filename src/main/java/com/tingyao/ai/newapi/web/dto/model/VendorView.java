package com.tingyao.ai.newapi.web.dto.model;

public class VendorView {

    private final Integer id;
    private final String name;
    private final String description;
    private final String icon;
    private final Integer status;
    private final Long createdTime;
    private final Long updatedTime;

    public VendorView(Integer id,
                      String name,
                      String description,
                      String icon,
                      Integer status,
                      Long createdTime,
                      Long updatedTime) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.icon = icon;
        this.status = status;
        this.createdTime = createdTime;
        this.updatedTime = updatedTime;
    }

    public Integer getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getIcon() {
        return icon;
    }

    public Integer getStatus() {
        return status;
    }

    public Long getCreatedTime() {
        return createdTime;
    }

    public Long getUpdatedTime() {
        return updatedTime;
    }
}
