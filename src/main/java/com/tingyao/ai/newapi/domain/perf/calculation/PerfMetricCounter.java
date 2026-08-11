package com.tingyao.ai.newapi.domain.perf.calculation;

import com.tingyao.ai.newapi.domain.perf.PerfCounterSnapshot;

/** 性能查询使用的计数累加与指标计算器。 */
public class PerfMetricCounter {

    /** 请求总数。 */
    private long requestCount;
    /** 成功请求数。 */
    private long successCount;
    /** 总延迟毫秒数。 */
    private long totalLatencyMs;
    /** 首令牌延迟总和。 */
    private long ttftSumMs;
    /** 首令牌样本数。 */
    private long ttftCount;
    /** 输出令牌总数。 */
    private long outputTokens;
    /** 生成耗时总和。 */
    private long generationMs;

    public static PerfMetricCounter from(long requestCount,
                                         long successCount,
                                         long totalLatencyMs,
                                         long ttftSumMs,
                                         long ttftCount,
                                         long outputTokens,
                                         long generationMs) {
        PerfMetricCounter counter = new PerfMetricCounter();
        counter.requestCount = requestCount;
        counter.successCount = successCount;
        counter.totalLatencyMs = totalLatencyMs;
        counter.ttftSumMs = ttftSumMs;
        counter.ttftCount = ttftCount;
        counter.outputTokens = outputTokens;
        counter.generationMs = generationMs;
        return counter;
    }

    public static PerfMetricCounter fromSnapshot(PerfCounterSnapshot snapshot) {
        PerfMetricCounter counter = new PerfMetricCounter();
        counter.requestCount = snapshot.getRequestCount();
        counter.successCount = snapshot.getSuccessCount();
        counter.totalLatencyMs = snapshot.getTotalLatencyMs();
        counter.ttftSumMs = snapshot.getTtftSumMs();
        counter.ttftCount = snapshot.getTtftCount();
        counter.outputTokens = snapshot.getOutputTokens();
        counter.generationMs = snapshot.getGenerationMs();
        return counter;
    }

    public void add(PerfMetricCounter other) {
        requestCount += other.requestCount;
        successCount += other.successCount;
        totalLatencyMs += other.totalLatencyMs;
        ttftSumMs += other.ttftSumMs;
        ttftCount += other.ttftCount;
        outputTokens += other.outputTokens;
        generationMs += other.generationMs;
    }

    public long getRequestCount() {
        return requestCount;
    }

    public long averageTtftMs() {
        return ttftCount <= 0L ? 0L : ttftSumMs / ttftCount;
    }

    public long averageLatencyMs() {
        return requestCount <= 0L ? 0L : totalLatencyMs / requestCount;
    }

    public double successRate() {
        if (requestCount <= 0L) {
            return 0.0D;
        }
        return roundTwoDecimals(successCount * 100.0D / requestCount);
    }

    /** Go 明细成功率不做两位小数截断。 */
    public double successRateRaw() {
        return requestCount <= 0L ? 0.0D : successCount * 100.0D / requestCount;
    }

    public double averageTps() {
        if (generationMs <= 0L) {
            return 0.0D;
        }
        return roundTwoDecimals(outputTokens / (generationMs / 1000.0D));
    }

    public double averageTpsRaw() {
        if (outputTokens <= 0L || generationMs <= 0L) {
            return 0.0D;
        }
        return outputTokens / (generationMs / 1000.0D);
    }

    private double roundTwoDecimals(double value) {
        return Math.round(value * 100.0D) / 100.0D;
    }
}
