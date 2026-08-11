package com.tingyao.ai.newapi.domain.task.model;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;

public class TaskUpstreamContext {

    /** 已选渠道的运行时地址。 */
    private final String baseUrl;

    /** 已选渠道的运行时密钥。 */
    private final String apiKey;

    /** 已完成映射的上游模型名。 */
    private final String upstreamModelName;

    /** 上游 API 版本，空值使用平台默认版本。 */
    private final String apiVersion;

    /** 已选渠道，仅供平台协议读取运行时配置。 */
    private final ChannelEntity channel;

    public TaskUpstreamContext(String baseUrl, String apiKey, String upstreamModelName, String apiVersion) {
        this(baseUrl, apiKey, upstreamModelName, apiVersion, null);
    }

    public TaskUpstreamContext(String baseUrl, String apiKey, String upstreamModelName, String apiVersion,
                               ChannelEntity channel) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.upstreamModelName = upstreamModelName;
        this.apiVersion = apiVersion;
        this.channel = channel;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getUpstreamModelName() {
        return upstreamModelName;
    }

    public String getApiVersion() {
        return apiVersion;
    }

    public ChannelEntity getChannel() {
        return channel;
    }
}
