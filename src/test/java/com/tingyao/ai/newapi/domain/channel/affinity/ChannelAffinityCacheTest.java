package com.tingyao.ai.newapi.domain.channel.affinity;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Ticker;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ChannelAffinityCache 基础行为校验
 * TTL 场景不做实际时序等待，避免测试变慢；仅验证 get / put / invalidate / 无效入参保护
 */
class ChannelAffinityCacheTest {

    @Test
    void putThenGetReturnsChannelId() {
        ChannelAffinityCache cache = newCache();
        cache.putWithTtl("k1", 42, 60);

        assertThat(cache.get("k1")).isEqualTo(42);
    }

    @Test
    void getReturnsNullWhenKeyMissing() {
        ChannelAffinityCache cache = newCache();

        assertThat(cache.get("missing")).isNull();
    }

    @Test
    void invalidateRemovesEntry() {
        ChannelAffinityCache cache = newCache();
        cache.putWithTtl("k1", 42, 60);
        cache.invalidate("k1");

        assertThat(cache.get("k1")).isNull();
    }

    @Test
    void putIgnoresInvalidInputs() {
        ChannelAffinityCache cache = newCache();
        cache.putWithTtl(null, 42, 60);
        cache.putWithTtl("", 42, 60);
        cache.putWithTtl("k1", 0, 60);
        cache.putWithTtl("k1", -1, 60);

        Cache<String, ChannelAffinityCache.CacheEntry> underlying = cache.underlying();
        assertThat(underlying.estimatedSize()).isZero();
    }

    @Test
    void putWithTtlExpiresEachEntryByItsOwnTtl() {
        MutableTicker ticker = new MutableTicker();
        ChannelAffinityCache cache = new ChannelAffinityCache(new ChannelAffinitySettingProvider(), ticker);
        cache.putWithTtl("short", 1, 1);
        cache.putWithTtl("long", 2, 3);

        ticker.advanceSeconds(2);
        cache.underlying().cleanUp();

        assertThat(cache.get("short")).isNull();
        assertThat(cache.get("long")).isEqualTo(2);
    }

    @Test
    void redisBackendUsesIdempotentFullKeyAndDelegatesToRedis() {
        ChannelAffinitySettingProvider provider = new ChannelAffinitySettingProvider();
        provider.getSetting().setCacheBackend("redis");
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(operations);
        when(operations.get(ChannelAffinityCache.NAMESPACE + ":k1")).thenReturn("42");
        ChannelAffinityCache cache = new ChannelAffinityCache(provider, redisTemplate);

        cache.putWithTtl(ChannelAffinityCache.NAMESPACE + ":k1", 42, 60);

        assertThat(cache.get("k1")).isEqualTo(42);
        verify(operations).set(
                org.mockito.ArgumentMatchers.eq(ChannelAffinityCache.NAMESPACE + ":k1"),
                org.mockito.ArgumentMatchers.eq("42"),
                org.mockito.ArgumentMatchers.any());
    }

    private ChannelAffinityCache newCache() {
        return new ChannelAffinityCache(new ChannelAffinitySettingProvider());
    }

    private static class MutableTicker implements Ticker {
        private final AtomicLong nanos = new AtomicLong();

        @Override
        public long read() {
            return nanos.get();
        }

        void advanceSeconds(long seconds) {
            nanos.addAndGet(TimeUnit.SECONDS.toNanos(seconds));
        }
    }
}
