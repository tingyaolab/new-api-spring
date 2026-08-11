package com.tingyao.ai.newapi.web.dto.model;

public class ModelUpsertRequest {

    private Integer id;

    private String modelName;

    private String description;
    private String icon;
    private String tags;
    private Integer vendorId;
    private String endpoints;
    private Integer status;
    private Integer syncOfficial;
    private Integer nameRule;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public String getTags() {
        return tags;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }

    public Integer getVendorId() {
        return vendorId;
    }

    public void setVendorId(Integer vendorId) {
        this.vendorId = vendorId;
    }

    public String getEndpoints() {
        return endpoints;
    }

    public void setEndpoints(String endpoints) {
        this.endpoints = endpoints;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getSyncOfficial() {
        return syncOfficial;
    }

    public void setSyncOfficial(Integer syncOfficial) {
        this.syncOfficial = syncOfficial;
    }

    public Integer getNameRule() {
        return nameRule;
    }

    public void setNameRule(Integer nameRule) {
        this.nameRule = nameRule;
    }
}
