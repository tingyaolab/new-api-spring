package com.tingyao.ai.newapi.domain.billing.model;

import java.util.LinkedHashMap;
import java.util.Map;

public class TaskBillingReserveRequest {

    /** 订阅预扣幂等使用的请求标识。 */
    private final String requestId;
    /** 任务所属用户和令牌。 */
    private final Integer userId;
    private final Integer tokenId;
    /** 任务提交时的原始模型和分组。 */
    private final String modelName;
    private final String group;
    private final Integer channelType;
    /** 平台适配器计算的时长、分辨率等倍率。 */
    private final Map<String, Double> otherRatios;

    public TaskBillingReserveRequest(String requestId, Integer userId, Integer tokenId, String modelName,
                                     String group, Integer channelType, Map<String, Double> otherRatios) {
        this.requestId = requestId;
        this.userId = userId;
        this.tokenId = tokenId;
        this.modelName = modelName;
        this.group = group;
        this.channelType = channelType;
        this.otherRatios = otherRatios == null ? new LinkedHashMap<>() : new LinkedHashMap<>(otherRatios);
    }

    public String getRequestId() { return requestId; }
    public Integer getUserId() { return userId; }
    public Integer getTokenId() { return tokenId; }
    public String getModelName() { return modelName; }
    public String getGroup() { return group; }
    public Integer getChannelType() { return channelType; }
    public Map<String, Double> getOtherRatios() { return new LinkedHashMap<>(otherRatios); }
}
