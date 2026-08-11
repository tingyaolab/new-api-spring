package com.tingyao.ai.newapi.web.dto.channel;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChannelPayloadRequest {

    private Integer id;
    private Integer type;
    private String key;
    private String openaiOrganization;
    private String testModel;
    private String name;
    private Integer weight;
    private Long priority;
    private Integer autoBan;
    private String baseUrl;
    private String other;
    private String models;
    private String modelMapping;
    private String statusCodeMapping;
    private String group;
    private String tag;
    private String setting;
    private String paramOverride;
    private String headerOverride;
    private String settings;
    private String remark;
    private String channelInfo;
    private String otherInfo;
}
