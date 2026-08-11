package com.tingyao.ai.newapi.domain.perf;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * RelayPerformanceSampler 单元测试
 * 覆盖非流式无 TTFT、流式含 TTFT 语义，以及采样异常吞掉不外抛
 */
class RelayPerformanceSamplerTest {

    /** 固定 endMillis = 1767243600123L */
    private static final long FIXED_END_MILLIS = 1767243600123L;

    private PerfMetricAggregator aggregator;
    private Clock clock;
    private RelayPerformanceSampler sampler;

    @BeforeEach
    void setUp() {
        aggregator = mock(PerfMetricAggregator.class);
        clock = Clock.fixed(Instant.ofEpochMilli(FIXED_END_MILLIS), ZoneOffset.UTC);
        sampler = new RelayPerformanceSampler(aggregator, clock);
    }

    @Test
    void recordNonStream_populatesLatencyWithoutTtft() {
        long startMillis = FIXED_END_MILLIS - 500L;
        RelayContext relayContext = buildRelayContext("gpt-4o", "vip");

        sampler.recordNonStream(relayContext, startMillis, true, 128L);

        ArgumentCaptor<RelayPerformanceSample> sampleCaptor = ArgumentCaptor.forClass(RelayPerformanceSample.class);
        ArgumentCaptor<Boolean> hasTtftCaptor = ArgumentCaptor.forClass(Boolean.class);
        verify(aggregator).record(sampleCaptor.capture(), hasTtftCaptor.capture());

        RelayPerformanceSample sample = sampleCaptor.getValue();
        assertThat(sample.getModelName()).isEqualTo("gpt-4o");
        assertThat(sample.getGroup()).isEqualTo("vip");
        assertThat(sample.isSuccess()).isTrue();
        assertThat(sample.getTotalLatencyMs()).isEqualTo(500L);
        assertThat(sample.getTtftMs()).isZero();
        assertThat(sample.getGenerationMs()).isEqualTo(500L);
        assertThat(sample.getOutputTokens()).isEqualTo(128L);
        assertThat(sample.getTimestampSeconds()).isEqualTo(FIXED_END_MILLIS / 1000L);
        assertThat(hasTtftCaptor.getValue()).isFalse();
    }

    @Test
    void recordStream_withFirstResponseComputesTtftAndGenerationMs() {
        long startMillis = FIXED_END_MILLIS - 1000L;
        long firstResponseMillis = FIXED_END_MILLIS - 700L;
        RelayContext relayContext = buildRelayContext("claude-3.5", "default");

        sampler.recordStream(relayContext, startMillis, firstResponseMillis, true, 64L);

        ArgumentCaptor<RelayPerformanceSample> sampleCaptor = ArgumentCaptor.forClass(RelayPerformanceSample.class);
        ArgumentCaptor<Boolean> hasTtftCaptor = ArgumentCaptor.forClass(Boolean.class);
        verify(aggregator).record(sampleCaptor.capture(), hasTtftCaptor.capture());

        RelayPerformanceSample sample = sampleCaptor.getValue();
        assertThat(sample.getTotalLatencyMs()).isEqualTo(1000L);
        assertThat(sample.getTtftMs()).isEqualTo(300L);
        assertThat(sample.getGenerationMs()).isEqualTo(700L);
        assertThat(sample.getOutputTokens()).isEqualTo(64L);
        assertThat(hasTtftCaptor.getValue()).isTrue();
    }

    @Test
    void recordStream_withoutFirstResponseFallsBackToNonTtft() {
        long startMillis = FIXED_END_MILLIS - 800L;
        RelayContext relayContext = buildRelayContext("gpt-4o", "default");

        sampler.recordStream(relayContext, startMillis, 0L, false, 0L);

        ArgumentCaptor<RelayPerformanceSample> sampleCaptor = ArgumentCaptor.forClass(RelayPerformanceSample.class);
        ArgumentCaptor<Boolean> hasTtftCaptor = ArgumentCaptor.forClass(Boolean.class);
        verify(aggregator).record(sampleCaptor.capture(), hasTtftCaptor.capture());

        RelayPerformanceSample sample = sampleCaptor.getValue();
        assertThat(sample.isSuccess()).isFalse();
        assertThat(sample.getTtftMs()).isZero();
        assertThat(sample.getGenerationMs()).isEqualTo(800L);
        assertThat(hasTtftCaptor.getValue()).isFalse();
    }

    @Test
    void recordNonStream_swallowsAggregatorException() {
        doThrow(new IllegalStateException("boom"))
                .when(aggregator).record(any(RelayPerformanceSample.class), anyBoolean());
        RelayContext relayContext = buildRelayContext("gpt-4o", "default");

        sampler.recordNonStream(relayContext, FIXED_END_MILLIS - 100L, true, 10L);
        // 未抛异常即通过
    }

    @Test
    void recordNonStream_skipsWhenRelayContextNull() {
        sampler.recordNonStream(null, FIXED_END_MILLIS - 100L, true, 10L);

        verify(aggregator, never()).record(any(RelayPerformanceSample.class), anyBoolean());
    }

    private RelayContext buildRelayContext(String modelName, String group) {
        TokenContext tokenContext = mock(TokenContext.class);
        ValidatedRelayChatRequest validatedRequest = mock(ValidatedRelayChatRequest.class);
        return new RelayContext(tokenContext, validatedRequest, group, modelName, modelName, 0, null, null);
    }
}
