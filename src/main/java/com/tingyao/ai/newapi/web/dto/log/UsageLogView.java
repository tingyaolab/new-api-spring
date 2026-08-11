package com.tingyao.ai.newapi.web.dto.log;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;

@Getter
public class UsageLogView {

    /** 日志 ID */
    private final Integer id;

    /** 用户 ID */
    @JsonProperty("user_id")
    private final Integer userId;

    /** 创建时间戳 */
    @JsonProperty("created_at")
    private final Long createdAt;

    /** 日志类型 */
    private final Integer type;
    /** 日志内容 */
    private final String content;
    /** 用户名 */
    private final String username;

    /** 令牌名称 */
    @JsonProperty("token_name")
    private final String tokenName;

    /** 模型名称 */
    @JsonProperty("model_name")
    private final String modelName;

    /** 消耗额度 */
    private final Integer quota;

    /** 提示 tokens */
    @JsonProperty("prompt_tokens")
    private final Integer promptTokens;

    /** 补全 tokens */
    @JsonProperty("completion_tokens")
    private final Integer completionTokens;

    /** 请求耗时 */
    @JsonProperty("use_time")
    private final Integer useTime;

    /** 是否流式 */
    @JsonProperty("is_stream")
    private final Boolean stream;

    /** 渠道 ID */
    private final Integer channel;

    /** 渠道名称 */
    @JsonProperty("channel_name")
    private final String channelName;

    /** 令牌 ID */
    @JsonProperty("token_id")
    private final Integer tokenId;

    /** 请求分组 */
    @JsonProperty("group")
    private final String logGroup;

    /** 客户端 IP */
    private final String ip;

    /** 请求 ID */
    @JsonProperty("request_id")
    private final String requestId;

    /** 上游请求 ID */
    @JsonProperty("upstream_request_id")
    private final String upstreamRequestId;

    /** 扩展 JSON */
    private final String other;

    public UsageLogView(Integer id,
                        Integer userId,
                        Long createdAt,
                        Integer type,
                        String content,
                        String username,
                        String tokenName,
                        String modelName,
                        Integer quota,
                        Integer promptTokens,
                        Integer completionTokens,
                        Integer useTime,
                        Boolean stream,
                        Integer channel,
                        String channelName,
                        Integer tokenId,
                        String logGroup,
                        String ip,
                        String requestId,
                        String upstreamRequestId,
                        String other) {
        this.id = id;
        this.userId = userId;
        this.createdAt = createdAt;
        this.type = type;
        this.content = content;
        this.username = username;
        this.tokenName = tokenName;
        this.modelName = modelName;
        this.quota = quota;
        this.promptTokens = promptTokens;
        this.completionTokens = completionTokens;
        this.useTime = useTime;
        this.stream = stream;
        this.channel = channel;
        this.channelName = channelName;
        this.tokenId = tokenId;
        this.logGroup = logGroup;
        this.ip = ip;
        this.requestId = requestId;
        this.upstreamRequestId = upstreamRequestId;
        this.other = other;
    }

}
