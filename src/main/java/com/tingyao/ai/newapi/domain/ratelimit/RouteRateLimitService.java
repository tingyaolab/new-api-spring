package com.tingyao.ai.newapi.domain.ratelimit;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

@Service
public class RouteRateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RouteRateLimitService.class);
    private static final Duration REDIS_KEY_TTL = Duration.ofMinutes(20);

    private final NewApiProperties newApiProperties;
    private final InMemoryRateLimitWindow inMemoryRateLimitWindow;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final Clock clock;

    public RouteRateLimitService(NewApiProperties newApiProperties,
                                 InMemoryRateLimitWindow inMemoryRateLimitWindow,
                                 ObjectProvider<StringRedisTemplate> redisTemplateProvider,
                                 Clock clock) {
        this.newApiProperties = newApiProperties;
        this.inMemoryRateLimitWindow = inMemoryRateLimitWindow;
        this.redisTemplateProvider = redisTemplateProvider;
        this.clock = clock;
    }

    public boolean allowGlobalApi(String clientIp) {
        NewApiProperties.RateLimit rateLimit = newApiProperties.getRateLimit();
        RouteRateLimitRule rule = new RouteRateLimitRule(
                rateLimit.isGlobalApiEnabled(),
                rateLimit.getGlobalApiMaxRequests(),
                rateLimit.getGlobalApiDurationSeconds()
        );
        return allowClientIp("GA", clientIp, rule);
    }

    public boolean allowCritical(String clientIp) {
        NewApiProperties.RateLimit rateLimit = newApiProperties.getRateLimit();
        RouteRateLimitRule rule = new RouteRateLimitRule(
                rateLimit.isCriticalEnabled(),
                rateLimit.getCriticalMaxRequests(),
                rateLimit.getCriticalDurationSeconds()
        );
        return allowClientIp("CT", clientIp, rule);
    }

    public boolean allowSearch(Integer userId) {
        NewApiProperties.RateLimit rateLimit = newApiProperties.getRateLimit();
        RouteRateLimitRule rule = new RouteRateLimitRule(
                rateLimit.isSearchEnabled(),
                rateLimit.getSearchMaxRequests(),
                rateLimit.getSearchDurationSeconds()
        );
        return allowUser("SR", userId, rule);
    }

    private boolean allowClientIp(String mark, String clientIp, RouteRateLimitRule rule) {
        if (!rule.isLimited()) {
            return true;
        }
        String normalizedIp = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim();
        String redisKey = "rateLimit:" + mark + normalizedIp;
        String memoryKey = mark + normalizedIp;
        return allow(redisKey, memoryKey, rule);
    }

    private boolean allowUser(String mark, Integer userId, RouteRateLimitRule rule) {
        if (!rule.isLimited()) {
            return true;
        }
        if (userId == null || userId <= 0) {
            return false;
        }
        String redisKey = "rateLimit:" + mark + ":user:" + userId;
        String memoryKey = mark + ":user:" + userId;
        return allow(redisKey, memoryKey, rule);
    }

    private boolean allow(String redisKey, String memoryKey, RouteRateLimitRule rule) {
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            try {
                return allowWithRedis(redisTemplate, redisKey, rule);
            } catch (Exception exception) {
                log.warn("Redis route rate limit failed, falling back to in-memory limiter, key={}, reason={}",
                        redisKey, exception.getMessage());
            }
        }
        return inMemoryRateLimitWindow.allow(memoryKey, rule.getMaxRequests(), rule.getDurationSeconds());
    }

    private boolean allowWithRedis(StringRedisTemplate redisTemplate, String key, RouteRateLimitRule rule) {
        long now = clock.instant().getEpochSecond();
        List<String> values = redisTemplate.opsForList().range(key, 0, -1);
        if (values == null || values.size() < rule.getMaxRequests()) {
            pushRedisTimestamp(redisTemplate, key, now, rule.getMaxRequests());
            return true;
        }

        long oldestTimestamp = parseTimestamp(values.get(values.size() - 1));
        if (oldestTimestamp <= 0 || now - oldestTimestamp < rule.getDurationSeconds()) {
            redisTemplate.expire(key, REDIS_KEY_TTL);
            return false;
        }

        pushRedisTimestamp(redisTemplate, key, now, rule.getMaxRequests());
        return true;
    }

    private void pushRedisTimestamp(StringRedisTemplate redisTemplate, String key, long timestamp, int maxRequests) {
        // Go 使用 Redis list 保留窗口内最近请求时间；这里保持同一数据结构。
        redisTemplate.opsForList().leftPush(key, String.valueOf(timestamp));
        redisTemplate.opsForList().trim(key, 0, maxRequests - 1L);
        redisTemplate.expire(key, REDIS_KEY_TTL);
    }

    private long parseTimestamp(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            return -1L;
        }
        try {
            return Long.parseLong(rawValue.trim());
        } catch (NumberFormatException exception) {
            return -1L;
        }
    }
}
