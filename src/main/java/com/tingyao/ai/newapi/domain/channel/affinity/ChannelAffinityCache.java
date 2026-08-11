package com.tingyao.ai.newapi.domain.channel.affinity;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Component
public class ChannelAffinityCache {

    public static final String NAMESPACE = "new-api:channel_affinity:v1";
    private static final int DEFAULT_CAPACITY = 100_000;
    private static final Duration DEFAULT_TTL = Duration.ofSeconds(3600);
    private static final String BACKEND_REDIS = "redis";

    private final @Nullable Cache<String, CacheEntry> localCache;
    private final @Nullable ChannelAffinityRedisCache redisCache;
    private final String cacheBackend;
    private final int capacity;
    private final long defaultTtlNanos;

    public ChannelAffinityCache(ChannelAffinitySettingProvider settingProvider) {
        this(settingProvider, Ticker.systemTicker(), null);
    }

    @Autowired
    public ChannelAffinityCache(ChannelAffinitySettingProvider settingProvider,
                                @Nullable StringRedisTemplate redisTemplate) {
        this(settingProvider, Ticker.systemTicker(), redisTemplate);
    }

    ChannelAffinityCache(ChannelAffinitySettingProvider settingProvider, Ticker ticker) {
        this(settingProvider, ticker, null);
    }

    ChannelAffinityCache(ChannelAffinitySettingProvider settingProvider,
                         Ticker ticker,
                         @Nullable StringRedisTemplate redisTemplate) {
        ChannelAffinitySetting setting = settingProvider.getSetting();
        this.cacheBackend = normalizeBackend(setting.getCacheBackend(), redisTemplate);
        this.capacity = setting.getMaxEntries() > 0 ? setting.getMaxEntries() : DEFAULT_CAPACITY;
        Duration ttl = setting.getDefaultTtlSeconds() > 0
                ? Duration.ofSeconds(setting.getDefaultTtlSeconds())
                : DEFAULT_TTL;
        this.defaultTtlNanos = ttl.toNanos();

        if (BACKEND_REDIS.equals(this.cacheBackend)) {
            this.redisCache = new ChannelAffinityRedisCache(redisTemplate);
            this.localCache = null;
        } else {
            this.redisCache = null;
            this.localCache = buildLocalCache(ticker);
        }
    }

    public Integer get(String cacheKey) {
        String fullKey = fullKey(cacheKey);
        if (fullKey == null) {
            return null;
        }
        if (redisCache != null) {
            return redisCache.get(fullKey).orElse(null);
        }
        CacheEntry entry = localCache == null ? null : localCache.getIfPresent(fullKey);
        return entry == null ? null : entry.getChannelId();
    }

    /** 按规则 TTL 写入，<=0 时回退默认 TTL */
    public void putWithTtl(String cacheKey, int channelId, int ttlSeconds) {
        String fullKey = fullKey(cacheKey);
        if (fullKey == null || channelId <= 0) {
            return;
        }
        long ttlNanos = ttlSeconds > 0 ? TimeUnit.SECONDS.toNanos(ttlSeconds) : defaultTtlNanos;
        if (redisCache != null) {
            redisCache.put(fullKey, channelId, Duration.ofNanos(ttlNanos));
            return;
        }
        if (localCache != null) {
            localCache.put(fullKey, new CacheEntry(channelId, ttlNanos));
        }
    }

    public void invalidate(String cacheKey) {
        String fullKey = fullKey(cacheKey);
        if (fullKey == null) {
            return;
        }
        if (redisCache != null) {
            redisCache.invalidate(fullKey);
            return;
        }
        if (localCache != null) {
            localCache.invalidate(fullKey);
        }
    }

    public List<String> keysSnapshot() {
        if (redisCache != null) {
            return redisCache.keys(NAMESPACE + ":*");
        }
        if (localCache == null) {
            return List.of();
        }
        localCache.cleanUp();
        return new ArrayList<>(localCache.asMap().keySet());
    }

    public int invalidateAllEntries() {
        if (redisCache != null) {
            return redisCache.deleteByPattern(NAMESPACE + ":*");
        }
        if (localCache == null) {
            return 0;
        }
        int size = safeSize(localCache.estimatedSize());
        localCache.invalidateAll();
        return size;
    }

    public int invalidateByRuleNamePrefix(String ruleName) {
        if (ruleName == null || ruleName.isBlank()) {
            return 0;
        }
        String prefix = NAMESPACE + ":" + ruleName.trim() + ":";
        if (redisCache != null) {
            return redisCache.deleteByPattern(prefix + "*");
        }
        if (localCache == null) {
            return 0;
        }
        List<String> matchedKeys = localCache.asMap().keySet().stream()
                .filter(key -> key.startsWith(prefix))
                .toList();
        localCache.invalidateAll(matchedKeys);
        return matchedKeys.size();
    }

    public int capacity() {
        return capacity;
    }

    public String algorithm() {
        return BACKEND_REDIS.equals(cacheBackend) ? "Redis" : "LRU";
    }

    public long estimatedSize() {
        if (redisCache != null) {
            return keysSnapshot().size();
        }
        if (localCache == null) {
            return 0;
        }
        localCache.cleanUp();
        return localCache.estimatedSize();
    }

    Cache<String, CacheEntry> underlying() {
        if (localCache == null) {
            throw new IllegalStateException("Local cache is not enabled");
        }
        return localCache;
    }

    private Cache<String, CacheEntry> buildLocalCache(Ticker ticker) {
        return Caffeine.newBuilder()
                .maximumSize(this.capacity)
                .ticker(ticker)
                .expireAfter(new Expiry<String, CacheEntry>() {
                    @Override
                    public long expireAfterCreate(String key, CacheEntry value, long currentTime) {
                        return value.getTtlNanos();
                    }

                    @Override
                    public long expireAfterUpdate(String key, CacheEntry value, long currentTime, long currentDuration) {
                        return value.getTtlNanos();
                    }

                    @Override
                    public long expireAfterRead(String key, CacheEntry value, long currentTime, long currentDuration) {
                        return currentDuration;
                    }
                })
                .build();
    }

    private String normalizeBackend(String backend, @Nullable StringRedisTemplate redisTemplate) {
        String normalized = backend == null ? "local" : backend.trim().toLowerCase(Locale.ROOT);
        if (BACKEND_REDIS.equals(normalized) && redisTemplate != null) {
            return BACKEND_REDIS;
        }
        return "local";
    }

    private String fullKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String normalized = key.trim();
        return normalized.startsWith(NAMESPACE + ":") ? normalized : NAMESPACE + ":" + normalized;
    }

    private int safeSize(long size) {
        return size > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) size;
    }

    static class CacheEntry {
        private final int channelId;
        private final long ttlNanos;

        CacheEntry(int channelId, long ttlNanos) {
            this.channelId = channelId;
            this.ttlNanos = ttlNanos;
        }

        int getChannelId() {
            return channelId;
        }

        long getTtlNanos() {
            return ttlNanos;
        }
    }
}
