package com.tingyao.ai.newapi.web.dto.model;

import java.util.List;

public class ModelView {

    private final Integer id;
    private final String modelName;
    private final String description;
    private final String icon;
    private final String tags;
    private final Integer vendorId;
    private final String endpoints;
    private final Integer status;
    private final Integer syncOfficial;
    private final Integer nameRule;
    private final Long createdTime;
    private final Long updatedTime;
    private final List<BoundChannelView> boundChannels;
    private final List<String> enableGroups;
    private final List<Integer> quotaTypes;
    private final List<String> matchedModels;
    private final Integer matchedCount;

    public ModelView(Integer id,
                     String modelName,
                     String description,
                     String icon,
                     String tags,
                     Integer vendorId,
                     String endpoints,
                     Integer status,
                     Integer syncOfficial,
                     Integer nameRule,
                     Long createdTime,
                     Long updatedTime,
                     List<BoundChannelView> boundChannels,
                     List<String> enableGroups,
                     List<Integer> quotaTypes,
                     List<String> matchedModels,
                     Integer matchedCount) {
        this.id = id;
        this.modelName = modelName;
        this.description = description;
        this.icon = icon;
        this.tags = tags;
        this.vendorId = vendorId;
        this.endpoints = endpoints;
        this.status = status;
        this.syncOfficial = syncOfficial;
        this.nameRule = nameRule;
        this.createdTime = createdTime;
        this.updatedTime = updatedTime;
        this.boundChannels = boundChannels;
        this.enableGroups = enableGroups;
        this.quotaTypes = quotaTypes;
        this.matchedModels = matchedModels;
        this.matchedCount = matchedCount;
    }

    public Integer getId() {
        return id;
    }

    public String getModelName() {
        return modelName;
    }

    public String getDescription() {
        return description;
    }

    public String getIcon() {
        return icon;
    }

    public String getTags() {
        return tags;
    }

    public Integer getVendorId() {
        return vendorId;
    }

    public String getEndpoints() {
        return endpoints;
    }

    public Integer getStatus() {
        return status;
    }

    public Integer getSyncOfficial() {
        return syncOfficial;
    }

    public Integer getNameRule() {
        return nameRule;
    }

    public Long getCreatedTime() {
        return createdTime;
    }

    public Long getUpdatedTime() {
        return updatedTime;
    }

    public List<BoundChannelView> getBoundChannels() {
        return boundChannels;
    }

    public List<String> getEnableGroups() {
        return enableGroups;
    }

    public List<Integer> getQuotaTypes() {
        return quotaTypes;
    }

    public List<String> getMatchedModels() {
        return matchedModels;
    }

    public Integer getMatchedCount() {
        return matchedCount;
    }
}
