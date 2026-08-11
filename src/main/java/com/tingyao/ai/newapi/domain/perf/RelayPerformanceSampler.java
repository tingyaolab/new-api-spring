package com.tingyao.ai.newapi.domain.perf;

import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;

/**
 * Relay 收尾采样入口
 * 对应 Go pkg/perf_metrics/metrics.go 中的 RecordRelaySample
 * 采样失败绝不影响主链
 */
@Service
public class RelayPerformanceSampler {

    private static final Logger log = LoggerFactory.getLogger(RelayPerformanceSampler.class);

    private final PerfMetricAggregator perfMetricAggregator;
    private final Clock clock;

    public RelayPerformanceSampler(PerfMetricAggregator perfMetricAggregator, Clock clock) {
        this.perfMetricAggregator = perfMetricAggregator;
        this.clock = clock;
    }

    /**
     * 非流式采样：无 TTFT，generationMs = totalLatencyMs
     */
    public void recordNonStream(RelayContext relayContext, long startTimeMillis, boolean success, long outputTokens) {
        if (relayContext == null) {
            return;
        }
        try {
            long endMillis = clock.millis();
            long latencyMs = Math.max(0L, endMillis - startTimeMillis);
            RelayPerformanceSample sample = buildBase(relayContext, endMillis, success, outputTokens)
                    .totalLatencyMs(latencyMs)
                    .ttftMs(0L)
                    .generationMs(latencyMs)
                    .build();
            perfMetricAggregator.record(sample, false);
        } catch (RuntimeException exception) {
            logSuppressed(relayContext, exception);
        }
    }

    /**
     * 流式采样：有首字节则记 TTFT，generationMs 为首字节后的耗时
     * @param firstResponseMillis 首次向下游 flush chunk 的毫秒时间戳，未发送时传 0 或负值
     */
    public void recordStream(RelayContext relayContext,
                             long startTimeMillis,
                             long firstResponseMillis,
                             boolean success,
                             long outputTokens) {
        if (relayContext == null) {
            return;
        }
        try {
            long endMillis = clock.millis();
            long latencyMs = Math.max(0L, endMillis - startTimeMillis);
            boolean hasTtft = firstResponseMillis > 0L && firstResponseMillis >= startTimeMillis;
            long ttftMs = hasTtft ? Math.max(0L, firstResponseMillis - startTimeMillis) : 0L;
            long generationMs = latencyMs;
            if (hasTtft) {
                long afterFirst = endMillis - firstResponseMillis;
                if (afterFirst > 0L) {
                    generationMs = afterFirst;
                }
            }
            RelayPerformanceSample sample = buildBase(relayContext, endMillis, success, outputTokens)
                    .totalLatencyMs(latencyMs)
                    .ttftMs(ttftMs)
                    .generationMs(generationMs)
                    .build();
            perfMetricAggregator.record(sample, hasTtft);
        } catch (RuntimeException exception) {
            logSuppressed(relayContext, exception);
        }
    }

    private RelayPerformanceSample.Builder buildBase(RelayContext relayContext,
                                                     long endMillis,
                                                     boolean success,
                                                     long outputTokens) {
        return RelayPerformanceSample.builder()
                .modelName(relayContext.getRequestModel())
                .group(relayContext.getEffectiveGroup())
                .timestampSeconds(endMillis / 1000L)
                .success(success)
                .outputTokens(outputTokens);
    }

    private void logSuppressed(RelayContext relayContext, RuntimeException exception) {
        log.warn("Perf sample skipped, model={}, group={}, reason={}",
                relayContext.getRequestModel(),
                relayContext.getEffectiveGroup(),
                exception.getMessage());
    }
}
