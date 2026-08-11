package com.tingyao.ai.newapi.domain.usage.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** 一次刷盘需要处理的请求数与渠道额度增量。 */
public class UsageAccountingBatch {

    private final Map<Integer, Long> userRequestCounts;
    private final Map<Integer, Long> channelUsedQuotas;

    public UsageAccountingBatch(Map<Integer, Long> userRequestCounts,
                                Map<Integer, Long> channelUsedQuotas) {
        this.userRequestCounts = new LinkedHashMap<>(userRequestCounts);
        this.channelUsedQuotas = new LinkedHashMap<>(channelUsedQuotas);
    }

    public Map<Integer, Long> getUserRequestCounts() {
        return userRequestCounts;
    }

    public Map<Integer, Long> getChannelUsedQuotas() {
        return channelUsedQuotas;
    }

    public boolean isEmpty() {
        return userRequestCounts.isEmpty() && channelUsedQuotas.isEmpty();
    }
}
