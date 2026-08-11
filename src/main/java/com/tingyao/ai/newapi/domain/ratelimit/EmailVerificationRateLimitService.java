package com.tingyao.ai.newapi.domain.ratelimit;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.ratelimit.model.EmailVerificationRateLimitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** 复刻 Go EmailVerificationRateLimit 的 IP 维度 2 次/30 秒限制。 */
@Service
public class EmailVerificationRateLimitService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationRateLimitService.class);
    private static final int MAX_REQUESTS = 2;
    private static final int DURATION_SECONDS = 30;
    private static final String REDIS_KEY_PREFIX = "emailVerification:EV:";

    private final NewApiProperties newApiProperties;
    private final InMemoryRateLimitWindow inMemoryRateLimitWindow;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    public EmailVerificationRateLimitService(NewApiProperties newApiProperties,
                                             InMemoryRateLimitWindow inMemoryRateLimitWindow,
                                             ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this.newApiProperties = newApiProperties;
        this.inMemoryRateLimitWindow = inMemoryRateLimitWindow;
        this.redisTemplateProvider = redisTemplateProvider;
    }

    /** Redis 不可用时回退内存窗口，和 Go 中间件一致。 */
    public EmailVerificationRateLimitResult tryAcquire(String clientIp) {
        String normalizedIp = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim();
        if (newApiProperties.getRedis().isEnabled()) {
            StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
            if (redisTemplate != null) {
                try {
                    return tryAcquireWithRedis(redisTemplate, normalizedIp);
                } catch (RuntimeException exception) {
                    log.warn("Email verification Redis rate limit failed, falling back to memory, reason={}",
                            exception.getMessage());
                }
            }
        }
        return tryAcquireWithMemory(normalizedIp);
    }

    private EmailVerificationRateLimitResult tryAcquireWithRedis(StringRedisTemplate redisTemplate, String clientIp) {
        String key = REDIS_KEY_PREFIX + clientIp;
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, Duration.ofSeconds(DURATION_SECONDS));
        }
        if (count != null && count <= MAX_REQUESTS) {
            return EmailVerificationRateLimitResult.allowed();
        }
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        long waitSeconds = ttl == null || ttl <= 0 ? DURATION_SECONDS : ttl;
        return EmailVerificationRateLimitResult.rejected(waitSeconds);
    }

    private EmailVerificationRateLimitResult tryAcquireWithMemory(String clientIp) {
        boolean allowed = inMemoryRateLimitWindow.allow("EV:" + clientIp, MAX_REQUESTS, DURATION_SECONDS);
        return allowed ? EmailVerificationRateLimitResult.allowed() : EmailVerificationRateLimitResult.rejected(0L);
    }
}
