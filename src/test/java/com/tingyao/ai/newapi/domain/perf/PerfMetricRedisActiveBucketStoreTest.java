package com.tingyao.ai.newapi.domain.perf;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PerfMetricRedisActiveBucketStoreTest {

    @Test
    void recordWritesGoCompatibleHashFieldsAndTtl() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        HashOperations<String, Object, Object> hashOperations = mock(HashOperations.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        PerfMetricRedisActiveBucketStore store = new PerfMetricRedisActiveBucketStore(provider(redisTemplate));
        RelayPerformanceSample sample = RelayPerformanceSample.builder()
                .modelName("gpt-4o")
                .group("vip")
                .timestampSeconds(100L)
                .success(true)
                .totalLatencyMs(200L)
                .ttftMs(30L)
                .generationMs(150L)
                .outputTokens(12L)
                .build();

        store.record(new PerfBucketKey("gpt-4o", "vip", 3600L), sample, true);

        String key = "perf:gpt-4o:vip:3600";
        verify(hashOperations).increment(key, "req", 1L);
        verify(hashOperations).increment(key, "ok", 1L);
        verify(hashOperations).increment(key, "lat", 200L);
        verify(hashOperations).increment(key, "ttft", 30L);
        verify(hashOperations).increment(key, "ttft_n", 1L);
        verify(hashOperations).increment(key, "out", 12L);
        verify(hashOperations).increment(key, "gen_ms", 150L);
        verify(redisTemplate).expire(key, Duration.ofHours(1));
        verify(setOperations).add("perf:active:3600", key);
        verify(redisTemplate).expire("perf:active:3600", Duration.ofHours(1));
    }

    @Test
    void recordSkipsWhenRedisTemplateMissing() {
        PerfMetricRedisActiveBucketStore store = new PerfMetricRedisActiveBucketStore(provider(null));

        store.record(new PerfBucketKey("gpt-4o", "default", 3600L), RelayPerformanceSample.builder()
                .modelName("gpt-4o")
                .group("default")
                .timestampSeconds(100L)
                .success(false)
                .totalLatencyMs(200L)
                .build(), false);

        // No exception is the contract; there is no Redis mock to verify.
    }

    @Test
    void recordDoesNotWriteSuccessOrTtftWhenAbsent() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        HashOperations<String, Object, Object> hashOperations = mock(HashOperations.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        PerfMetricRedisActiveBucketStore store = new PerfMetricRedisActiveBucketStore(provider(redisTemplate));
        RelayPerformanceSample sample = RelayPerformanceSample.builder()
                .modelName("gpt-4o")
                .group("default")
                .timestampSeconds(100L)
                .success(false)
                .totalLatencyMs(200L)
                .build();

        store.record(new PerfBucketKey("gpt-4o", "default", 3600L), sample, false);

        String key = "perf:gpt-4o:default:3600";
        verify(hashOperations, never()).increment(key, "ok", 1L);
        verify(hashOperations, never()).increment(key, "ttft", 0L);
        verify(hashOperations, never()).increment(key, "ttft_n", 1L);
    }

    @Test
    void loadActiveBucketsReadsIndexedCrossNodeCounters() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        HashOperations<String, Object, Object> hashOperations = mock(HashOperations.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        String redisKey = "perf:gpt-4o:vip:3600";
        when(setOperations.members("perf:active:3600")).thenReturn(Set.of(redisKey));
        when(hashOperations.entries(redisKey)).thenReturn(Map.of(
                "req", "5", "ok", "4", "lat", "900", "ttft", "120", "ttft_n", "3",
                "out", "50", "gen_ms", "500"));
        PerfMetricRedisActiveBucketStore store = new PerfMetricRedisActiveBucketStore(provider(redisTemplate));

        Optional<Map<PerfBucketKey, PerfCounterSnapshot>> result = store.loadActiveBuckets(3600L);

        assertThat(result).isPresent();
        PerfCounterSnapshot snapshot = result.orElseThrow()
                .get(new PerfBucketKey("gpt-4o", "vip", 3600L));
        assertThat(snapshot.getRequestCount()).isEqualTo(5L);
        assertThat(snapshot.getSuccessCount()).isEqualTo(4L);
        assertThat(snapshot.getTotalLatencyMs()).isEqualTo(900L);
    }

    @Test
    void loadActiveBucketsReturnsUnavailableWhenRedisReadFails() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.members("perf:active:3600")).thenThrow(new RuntimeException("timeout"));
        PerfMetricRedisActiveBucketStore store = new PerfMetricRedisActiveBucketStore(provider(redisTemplate));

        assertThat(store.loadActiveBuckets(3600L)).isEmpty();
    }

    private ObjectProvider<StringRedisTemplate> provider(StringRedisTemplate redisTemplate) {
        return new ObjectProvider<>() {
            @Override
            public StringRedisTemplate getObject(Object... args) {
                return redisTemplate;
            }

            @Override
            public StringRedisTemplate getIfAvailable() {
                return redisTemplate;
            }

            @Override
            public StringRedisTemplate getIfUnique() {
                return redisTemplate;
            }

            @Override
            public StringRedisTemplate getObject() {
                return redisTemplate;
            }
        };
    }
}
