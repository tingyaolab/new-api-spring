package com.tingyao.ai.newapi.web.dto.channel;

import java.math.BigDecimal;
import java.util.Map;

public class ChannelView {

    private final Integer id;
    private final Integer type;
    private final String name;
    private final Integer status;
    private final Integer weight;
    private final Long priority;
    private final String baseUrl;
    private final String models;
    private final String group;
    private final Long usedQuota;
    private final BigDecimal balance;
    private final Long balanceUpdatedTime;
    private final Integer responseTime;
    private final Long testTime;
    private final Long createdTime;
    private final String tag;
    private final String modelMapping;
    private final String statusCodeMapping;
    private final Integer autoBan;
    private final String otherInfo;
    private final String remark;
    private final String setting;
    private final String paramOverride;
    private final String headerOverride;
    private final String settings;
    private final String openaiOrganization;
    private final String testModel;
    private final Map<String, Object> channelInfo;
    private final String other;

    public ChannelView(Integer id,
                       Integer type,
                       String name,
                       Integer status,
                       Integer weight,
                       Long priority,
                       String baseUrl,
                       String models,
                       String group,
                       Long usedQuota,
                       BigDecimal balance,
                       Long balanceUpdatedTime,
                       Integer responseTime,
                       Long testTime,
                       Long createdTime,
                       String tag,
                       String modelMapping,
                       String statusCodeMapping,
                       Integer autoBan,
                       String otherInfo,
                       String remark,
                       String setting,
                       String paramOverride,
                       String headerOverride,
                       String settings,
                       String openaiOrganization,
                       String testModel,
                       Map<String, Object> channelInfo,
                       String other) {
        this.id = id;
        this.type = type;
        this.name = name;
        this.status = status;
        this.weight = weight;
        this.priority = priority;
        this.baseUrl = baseUrl;
        this.models = models;
        this.group = group;
        this.usedQuota = usedQuota;
        this.balance = balance;
        this.balanceUpdatedTime = balanceUpdatedTime;
        this.responseTime = responseTime;
        this.testTime = testTime;
        this.createdTime = createdTime;
        this.tag = tag;
        this.modelMapping = modelMapping;
        this.statusCodeMapping = statusCodeMapping;
        this.autoBan = autoBan;
        this.otherInfo = otherInfo;
        this.remark = remark;
        this.setting = setting;
        this.paramOverride = paramOverride;
        this.headerOverride = headerOverride;
        this.settings = settings;
        this.openaiOrganization = openaiOrganization;
        this.testModel = testModel;
        this.channelInfo = channelInfo;
        this.other = other;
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

    public Integer getStatus() {
        return status;
    }

    public Integer getWeight() {
        return weight;
    }

    public Long getPriority() {
        return priority;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getModels() {
        return models;
    }

    public String getGroup() {
        return group;
    }

    public Long getUsedQuota() {
        return usedQuota;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public Long getBalanceUpdatedTime() {
        return balanceUpdatedTime;
    }

    public Integer getResponseTime() {
        return responseTime;
    }

    public Long getTestTime() {
        return testTime;
    }

    public Long getCreatedTime() {
        return createdTime;
    }

    public String getTag() {
        return tag;
    }

    public String getModelMapping() {
        return modelMapping;
    }

    public String getStatusCodeMapping() {
        return statusCodeMapping;
    }

    public Integer getAutoBan() {
        return autoBan;
    }

    public String getOtherInfo() {
        return otherInfo;
    }

    public String getRemark() {
        return remark;
    }

    public String getSetting() {
        return setting;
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

    public String getOpenaiOrganization() {
        return openaiOrganization;
    }

    public String getTestModel() {
        return testModel;
    }

    public Map<String, Object> getChannelInfo() {
        return channelInfo;
    }

    public String getOther() {
        return other;
    }
}
