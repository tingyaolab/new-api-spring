package com.tingyao.ai.newapi.domain.usage;

import com.tingyao.ai.newapi.domain.usage.model.UsageAccountingBatch;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/** 聚合不参与余额校验的使用量统计增量。 */
@Component
public class UsageAccountingBuffer {

    private final ReentrantLock lock = new ReentrantLock();
    private final Map<Integer, Long> userRequestCounts = new LinkedHashMap<>();
    private final Map<Integer, Long> channelUsedQuotas = new LinkedHashMap<>();

    public void add(Integer userId, Integer channelId, long quota) {
        lock.lock();
        try {
            Long mergedRequestCount = userId == null ? null
                    : Math.addExact(userRequestCounts.getOrDefault(userId, 0L), 1L);
            Long mergedChannelQuota = channelId == null || quota <= 0 ? null
                    : Math.addExact(channelUsedQuotas.getOrDefault(channelId, 0L), quota);
            // 两个增量先完成溢出校验，避免只写入其中一个维度。
            if (userId != null) {
                userRequestCounts.put(userId, mergedRequestCount);
            }
            if (channelId != null && quota > 0) {
                channelUsedQuotas.put(channelId, mergedChannelQuota);
            }
        } finally {
            lock.unlock();
        }
    }

    public UsageAccountingBatch drain() {
        lock.lock();
        try {
            UsageAccountingBatch batch = new UsageAccountingBatch(userRequestCounts, channelUsedQuotas);
            userRequestCounts.clear();
            channelUsedQuotas.clear();
            return batch;
        } finally {
            lock.unlock();
        }
    }

    public void restore(UsageAccountingBatch batch) {
        if (batch == null || batch.isEmpty()) {
            return;
        }
        lock.lock();
        try {
            mergeAll(userRequestCounts, batch.getUserRequestCounts());
            mergeAll(channelUsedQuotas, batch.getChannelUsedQuotas());
        } finally {
            lock.unlock();
        }
    }

    private void mergeAll(Map<Integer, Long> target, Map<Integer, Long> increments) {
        for (Map.Entry<Integer, Long> entry : increments.entrySet()) {
            target.merge(entry.getKey(), entry.getValue(), Math::addExact);
        }
    }
}
