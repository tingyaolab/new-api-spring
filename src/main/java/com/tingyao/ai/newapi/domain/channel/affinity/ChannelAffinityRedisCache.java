package com.tingyao.ai.newapi.domain.channel.affinity;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public class ChannelAffinityRedisCache {

    private final StringRedisTemplate redisTemplate;

    public ChannelAffinityRedisCache(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public Optional<Integer> get(String key) {
        try {
            String value = redisTemplate.opsForValue().get(key);
            if (value == null) {
                return Optional.empty();
            }
            return Optional.of(Integer.parseInt(value));
        } catch (Exception e) {
            // Log error
            return Optional.empty();
        }
    }

    public void put(String key, int channelId, Duration ttl) {
        try {
            redisTemplate.opsForValue().set(key, String.valueOf(channelId), ttl);
        } catch (Exception e) {
            // Log error
        }
    }

    public void invalidate(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception e) {
            // Log error
        }
    }

    public List<String> keys(String pattern) {
        List<String> keys = new ArrayList<>();
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions()
                .match(pattern)
                .count(1000)
                .build())) {
            while (cursor.hasNext()) {
                keys.add(cursor.next());
            }
        } catch (Exception e) {
            // Log error
        }
        return keys;
    }

    public int deleteByPattern(String pattern) {
        List<String> keys = keys(pattern);
        if (keys.isEmpty()) {
            return 0;
        }
        return deleteMany(keys);
    }

    private int deleteMany(Collection<String> keys) {
        try {
            Long deleted = redisTemplate.delete(keys);
            return deleted == null ? 0 : deleted.intValue();
        } catch (Exception e) {
            // Log error
            return 0;
        }
    }
}
