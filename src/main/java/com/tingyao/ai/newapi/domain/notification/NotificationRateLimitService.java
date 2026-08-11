package com.tingyao.ai.newapi.domain.notification;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.bootstrap.config.NotificationProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

/** 按用户和通知事件限制同一时间窗口内的发送次数。 */
@Service
public class NotificationRateLimitService {

    private static final Logger log = LoggerFactory.getLogger(NotificationRateLimitService.class);
    private static final DateTimeFormatter HOUR_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHH");

    private final NewApiProperties newApiProperties;
    private final NotificationProperties notificationProperties;
    private final Clock clock;
    private final StringRedisTemplate redisTemplate;
    private final Cache<String, AtomicInteger> memoryCounters;

    public NotificationRateLimitService(NewApiProperties newApiProperties,
                                        NotificationProperties notificationProperties,
                                        Clock clock,
                                        @Nullable StringRedisTemplate redisTemplate) {
        this.newApiProperties = newApiProperties;
        this.notificationProperties = notificationProperties;
        this.clock = clock;
        this.redisTemplate = redisTemplate;
        this.memoryCounters = Caffeine.newBuilder()
                .expireAfterWrite(resolveDuration())
                .build();
    }

    /** 每次调用均消耗次数，和 Go 在通道配置检查前限流的顺序一致。 */
    public boolean tryAcquire(Integer userId, String notificationType) {
        if (userId == null || notificationType == null || notificationType.isBlank()) {
            return false;
        }
        if (isRedisAvailable()) {
            return tryAcquireWithRedis(userId, notificationType);
        }
        return tryAcquireWithMemory(userId, notificationType);
    }

    private boolean tryAcquireWithRedis(Integer userId, String notificationType) {
        String key = buildRedisKey(userId, notificationType);
        try {
            Long count = redisTemplate.opsForValue().increment(key);
            // 仅首次写入过期时间，保证同一小时键使用固定的频控窗口。
            if (count != null && count == 1L) {
                redisTemplate.expire(key, resolveDuration());
            }
            return count != null && count <= resolveLimit();
        } catch (RuntimeException exception) {
            log.warn("Notification rate limit Redis operation failed, userId={}, type={}", userId, notificationType);
            return false;
        }
    }

    private boolean tryAcquireWithMemory(Integer userId, String notificationType) {
        // Redis 未启用时退化到单实例内存计数，保留本地开发可用性。
        AtomicInteger counter = memoryCounters.get(buildMemoryKey(userId, notificationType),
                ignored -> new AtomicInteger());
        return counter.incrementAndGet() <= resolveLimit();
    }

    private boolean isRedisAvailable() {
        return newApiProperties.getRedis().isEnabled() && redisTemplate != null;
    }

    private String buildRedisKey(Integer userId, String notificationType) {
        // Go 将小时放入键中，跨小时后自然切换到新的计数器。
        return "notify_limit:" + userId + ":" + notificationType + ":" + currentHour();
    }

    private String buildMemoryKey(Integer userId, String notificationType) {
        return userId + ":" + notificationType + ":" + currentHour();
    }

    private String currentHour() {
        return LocalDateTime.now(clock).format(HOUR_FORMATTER);
    }

    private int resolveLimit() {
        return Math.max(notificationProperties.getLimitCount(), 1);
    }

    private Duration resolveDuration() {
        return Duration.ofMinutes(Math.max(notificationProperties.getLimitDurationMinutes(), 1));
    }
}
