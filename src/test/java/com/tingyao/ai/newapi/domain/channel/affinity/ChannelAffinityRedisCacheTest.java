package com.tingyao.ai.newapi.domain.channel.affinity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChannelAffinityRedisCacheTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private ChannelAffinityRedisCache redisCache;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        redisCache = new ChannelAffinityRedisCache(redisTemplate);
    }

    @Test
    void get_shouldReturnValue_whenKeyExists() {
        when(valueOperations.get("key")).thenReturn("123");

        Optional<Integer> result = redisCache.get("key");

        assertTrue(result.isPresent());
        assertEquals(123, result.get());
    }

    @Test
    void get_shouldReturnEmpty_whenKeyDoesNotExist() {
        when(valueOperations.get("key")).thenReturn(null);

        Optional<Integer> result = redisCache.get("key");

        assertFalse(result.isPresent());
    }

    @Test
    void put_shouldCallRedisSet() {
        Duration ttl = Duration.ofSeconds(60);

        redisCache.put("key", 123, ttl);

        verify(valueOperations).set("key", "123", ttl);
    }

    @Test
    void invalidate_shouldCallRedisDelete() {
        redisCache.invalidate("key");

        verify(redisTemplate).delete("key");
    }
}
