package com.tingyao.ai.newapi.domain.usage;

import com.tingyao.ai.newapi.domain.usage.model.UsageAccountingBatch;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** 刷新使用量缓冲，并把失败增量恢复到下一批。 */
@Service
public class UsageAccountingFlushService {

    private final UsageAccountingBuffer usageAccountingBuffer;
    private final UsageAccountingWriteService usageAccountingWriteService;
    private final AtomicBoolean flushing = new AtomicBoolean(false);

    public UsageAccountingFlushService(UsageAccountingBuffer usageAccountingBuffer,
                                       UsageAccountingWriteService usageAccountingWriteService) {
        this.usageAccountingBuffer = usageAccountingBuffer;
        this.usageAccountingWriteService = usageAccountingWriteService;
    }

    public int flush() {
        if (!flushing.compareAndSet(false, true)) {
            return 0;
        }
        try {
            UsageAccountingBatch batch = usageAccountingBuffer.drain();
            if (batch.isEmpty()) {
                return 0;
            }
            Map<Integer, Long> failedRequestCounts = new LinkedHashMap<>();
            Map<Integer, Long> failedChannelQuotas = new LinkedHashMap<>();
            int flushedEntries = flushRequestCounts(batch, failedRequestCounts)
                    + flushChannelQuotas(batch, failedChannelQuotas);
            usageAccountingBuffer.restore(new UsageAccountingBatch(failedRequestCounts, failedChannelQuotas));
            return flushedEntries;
        } finally {
            flushing.set(false);
        }
    }

    private int flushRequestCounts(UsageAccountingBatch batch, Map<Integer, Long> failures) {
        int flushedEntries = 0;
        for (Map.Entry<Integer, Long> entry : batch.getUserRequestCounts().entrySet()) {
            if (usageAccountingWriteService.updateRequestCount(entry.getKey(), entry.getValue())) {
                flushedEntries++;
            } else {
                failures.put(entry.getKey(), entry.getValue());
            }
        }
        return flushedEntries;
    }

    private int flushChannelQuotas(UsageAccountingBatch batch, Map<Integer, Long> failures) {
        int flushedEntries = 0;
        for (Map.Entry<Integer, Long> entry : batch.getChannelUsedQuotas().entrySet()) {
            if (usageAccountingWriteService.updateChannelUsedQuota(entry.getKey(), entry.getValue())) {
                flushedEntries++;
            } else {
                failures.put(entry.getKey(), entry.getValue());
            }
        }
        return flushedEntries;
    }
}
