package com.tingyao.ai.newapi.web.dto.log;

/** 保留 token 日志返回类型名 */
public class TokenLogView extends UsageLogView {

    public TokenLogView(Integer id,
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
        super(id, userId, createdAt, type, content, username, tokenName, modelName, quota,
                promptTokens, completionTokens, useTime, stream, channel, channelName, tokenId,
                logGroup, ip, requestId, upstreamRequestId, other);
    }
}
