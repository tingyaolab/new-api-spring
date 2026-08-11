package com.tingyao.ai.newapi.domain.perf;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 本地热桶累加器
 * 对应 Go pkg/perf_metrics/types.go 中的 atomicBucket
 */
final class PerfAtomicBucket {

    /** 请求次数 */
    private final AtomicLong requestCount = new AtomicLong();

    /** 成功次数 */
    private final AtomicLong successCount = new AtomicLong();

    /** 总延迟毫秒数 */
    private final AtomicLong totalLatencyMs = new AtomicLong();

    /** 首 Token 延迟总和 */
    private final AtomicLong ttftSumMs = new AtomicLong();

    /** 首 Token 样本数 */
    private final AtomicLong ttftCount = new AtomicLong();

    /** 输出 Token 数 */
    private final AtomicLong outputTokens = new AtomicLong();

    /** 生成耗时毫秒数 */
    private final AtomicLong generationMs = new AtomicLong();

    /**
     * 单个样本累加，规则与 Go atomicBucket.add 保持一致
     */
    void add(RelayPerformanceSample sample, boolean hasTtft) {
        requestCount.incrementAndGet();
        if (sample.isSuccess()) {
            successCount.incrementAndGet();
        }
        if (sample.getTotalLatencyMs() > 0L) {
            totalLatencyMs.addAndGet(sample.getTotalLatencyMs());
        }
        if (hasTtft && sample.getTtftMs() >= 0L) {
            ttftSumMs.addAndGet(sample.getTtftMs());
            ttftCount.incrementAndGet();
        }
        if (sample.getOutputTokens() > 0L && sample.getGenerationMs() > 0L) {
            outputTokens.addAndGet(sample.getOutputTokens());
            generationMs.addAndGet(sample.getGenerationMs());
        }
    }

    /**
     * 一次性抽干所有计数字段，返回快照
     */
    PerfCounterSnapshot drain() {
        return new PerfCounterSnapshot(
                requestCount.getAndSet(0L),
                successCount.getAndSet(0L),
                totalLatencyMs.getAndSet(0L),
                ttftSumMs.getAndSet(0L),
                ttftCount.getAndSet(0L),
                outputTokens.getAndSet(0L),
                generationMs.getAndSet(0L)
        );
    }

    /**
     * 抽干后 upsert 失败需要回滚累加
     */
    void addCounters(PerfCounterSnapshot snapshot) {
        if (snapshot.getRequestCount() != 0L) {
            requestCount.addAndGet(snapshot.getRequestCount());
        }
        if (snapshot.getSuccessCount() != 0L) {
            successCount.addAndGet(snapshot.getSuccessCount());
        }
        if (snapshot.getTotalLatencyMs() != 0L) {
            totalLatencyMs.addAndGet(snapshot.getTotalLatencyMs());
        }
        if (snapshot.getTtftSumMs() != 0L) {
            ttftSumMs.addAndGet(snapshot.getTtftSumMs());
        }
        if (snapshot.getTtftCount() != 0L) {
            ttftCount.addAndGet(snapshot.getTtftCount());
        }
        if (snapshot.getOutputTokens() != 0L) {
            outputTokens.addAndGet(snapshot.getOutputTokens());
        }
        if (snapshot.getGenerationMs() != 0L) {
            generationMs.addAndGet(snapshot.getGenerationMs());
        }
    }

    /**
     * 只读快照，供实时查询合并使用
     */
    PerfCounterSnapshot snapshot() {
        return new PerfCounterSnapshot(
                requestCount.get(),
                successCount.get(),
                totalLatencyMs.get(),
                ttftSumMs.get(),
                ttftCount.get(),
                outputTokens.get(),
                generationMs.get()
        );
    }
}
