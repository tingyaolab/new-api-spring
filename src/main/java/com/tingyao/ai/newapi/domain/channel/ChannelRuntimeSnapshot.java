package com.tingyao.ai.newapi.domain.channel;

public class ChannelRuntimeSnapshot {

    private final Integer id;
    private final Integer type;
    private final String name;
    private final String baseUrl;
    private final String model;
    private final String group;
    private final Long priority;
    private final Integer weight;
    private final String modelMapping;
    private final String statusCodeMapping;
    private final String paramOverride;
    private final String headerOverride;
    private final String settings;

    public ChannelRuntimeSnapshot(Integer id,
                                  Integer type,
                                  String name,
                                  String baseUrl,
                                  String model,
                                  String group,
                                  Long priority,
                                  Integer weight,
                                  String modelMapping,
                                  String statusCodeMapping,
                                  String paramOverride,
                                  String headerOverride,
                                  String settings) {
        this.id = id;
        this.type = type;
        this.name = name;
        this.baseUrl = baseUrl;
        this.model = model;
        this.group = group;
        this.priority = priority;
        this.weight = weight;
        this.modelMapping = modelMapping;
        this.statusCodeMapping = statusCodeMapping;
        this.paramOverride = paramOverride;
        this.headerOverride = headerOverride;
        this.settings = settings;
    }

    public Integer getId() {
        return id;
    }

    public Integer getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getModel() {
        return model;
    }

    public String getGroup() {
        return group;
    }

    public Long getPriority() {
        return priority;
    }

    public Integer getWeight() {
        return weight;
    }

    public String getModelMapping() {
        return modelMapping;
    }

    public String getStatusCodeMapping() {
        return statusCodeMapping;
    }

    public String getParamOverride() {
        return paramOverride;
    }

    public String getHeaderOverride() {
        return headerOverride;
    }

    public String getSettings() {
        return settings;
    }
}
