package com.tingyao.ai.newapi.domain.ratelimit;

import com.tingyao.ai.newapi.common.context.TokenContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
public class ModelRequestRateLimitService {

    private static final Logger log = LoggerFactory.getLogger(ModelRequestRateLimitService.class);

    private static final String REDIS_TOTAL_PREFIX = "rateLimit:";
    private static final String REDIS_SUCCESS_PREFIX = "rateLimit:MRRLS:";
    private static final String MEMORY_TOTAL_PREFIX = "MRRL";
    private static final String MEMORY_SUCCESS_CHECK_PREFIX = "MRRLS";
    private static final DefaultRedisScript<Long> TOKEN_BUCKET_SCRIPT = buildTokenBucketScript();

    private final ModelRequestRateLimitOptionService optionService;
    private final InMemoryRateLimitWindow inMemoryRateLimitWindow;
    private final ObjectProvider<StringRedisTemplate> stringRedisTemplateProvider;
    private final Clock clock;

    public ModelRequestRateLimitService(ModelRequestRateLimitOptionService optionService,
                                        InMemoryRateLimitWindow inMemoryRateLimitWindow,
                                        ObjectProvider<StringRedisTemplate> stringRedisTemplateProvider,
                                        Clock clock) {
        this.optionService = optionService;
        this.inMemoryRateLimitWindow = inMemoryRateLimitWindow;
        this.stringRedisTemplateProvider = stringRedisTemplateProvider;
        this.clock = clock;
    }

    public ModelRequestRateLimitDecision checkBeforeRequest(TokenContext tokenContext) {
        ModelRequestRateLimitProperties properties = optionService.loadProperties();
        if (!properties.isEnabled()) {
            return ModelRequestRateLimitDecision.allowed();
        }

        ModelRequestRateLimitThreshold threshold = resolveThreshold(properties, tokenContext);
        long windowSeconds = properties.getDurationMinutes() * 60L;
        String userId = String.valueOf(tokenContext.getUserId());
        StringRedisTemplate stringRedisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (stringRedisTemplate != null) {
            try {
                return checkWithRedis(stringRedisTemplate, userId, threshold, properties.getDurationMinutes(), windowSeconds);
            } catch (Exception exception) {
                log.warn("Redis model request rate limit failed, falling back to in-memory limiter: {}", exception.getMessage());
            }
        }
        return checkWithMemory(userId, threshold, properties.getDurationMinutes(), windowSeconds);
    }

    public void recordSuccessfulRequest(TokenContext tokenContext) {
        ModelRequestRateLimitProperties properties = optionService.loadProperties();
        if (!properties.isEnabled()) {
            return;
        }

        ModelRequestRateLimitThreshold threshold = resolveThreshold(properties, tokenContext);
        if (threshold.getSuccessMaxCount() == 0) {
            return;
        }
        String userId = String.valueOf(tokenContext.getUserId());
        long windowSeconds = properties.getDurationMinutes() * 60L;
        StringRedisTemplate stringRedisTemplate = stringRedisTemplateProvider.getIfAvailable();
        if (stringRedisTemplate != null) {
            try {
                recordRedisSuccess(
                        stringRedisTemplate,
                        REDIS_SUCCESS_PREFIX + userId,
                        threshold.getSuccessMaxCount(),
                        windowSeconds
                );
                return;
            } catch (Exception exception) {
                log.warn("Redis model request success record failed, falling back to in-memory limiter: {}", exception.getMessage());
            }
        }
        inMemoryRateLimitWindow.allow(MEMORY_SUCCESS_CHECK_PREFIX + userId, threshold.getSuccessMaxCount(), windowSeconds);
    }

    private ModelRequestRateLimitDecision checkWithRedis(StringRedisTemplate stringRedisTemplate,
                                                         String userId,
                                                         ModelRequestRateLimitThreshold threshold,
                                                         int durationMinutes,
                                                         long windowSeconds) {
        if (!checkRedisSuccess(stringRedisTemplate, REDIS_SUCCESS_PREFIX + userId, threshold.getSuccessMaxCount(), windowSeconds)) {
            return ModelRequestRateLimitDecision.rejected(buildSuccessLimitMessage(durationMinutes, threshold.getSuccessMaxCount()));
        }
        if (threshold.getTotalMaxCount() > 0
                && !checkRedisTotal(stringRedisTemplate, REDIS_TOTAL_PREFIX + userId, threshold.getTotalMaxCount(), windowSeconds)) {
            return ModelRequestRateLimitDecision.rejected(buildTotalLimitMessage(durationMinutes, threshold.getTotalMaxCount()));
        }
        return ModelRequestRateLimitDecision.allowed();
    }

    private ModelRequestRateLimitDecision checkWithMemory(String userId,
                                                          ModelRequestRateLimitThreshold threshold,
                                                          int durationMinutes,
                                                          long windowSeconds) {
        if (threshold.getTotalMaxCount() > 0
                && !inMemoryRateLimitWindow.allow(MEMORY_TOTAL_PREFIX + userId, threshold.getTotalMaxCount(), windowSeconds)) {
            return ModelRequestRateLimitDecision.rejected(buildTotalLimitMessage(durationMinutes, threshold.getTotalMaxCount()));
        }
        // Match Go fallback behavior: the pre-check key is consumed before downstream execution.
        if (!inMemoryRateLimitWindow.allow(MEMORY_SUCCESS_CHECK_PREFIX + userId + "_check", threshold.getSuccessMaxCount(), windowSeconds)) {
            return ModelRequestRateLimitDecision.rejected(buildSuccessLimitMessage(durationMinutes, threshold.getSuccessMaxCount()));
        }
        return ModelRequestRateLimitDecision.allowed();
    }

    private boolean checkRedisTotal(StringRedisTemplate stringRedisTemplate, String key, int maxCount, long windowSeconds) {
        long requested = windowSeconds;
        long rate = maxCount;
        long capacity = maxCount * windowSeconds;
        Long allowed = stringRedisTemplate.execute(
                TOKEN_BUCKET_SCRIPT,
                Collections.singletonList(key),
                String.valueOf(requested),
                String.valueOf(rate),
                String.valueOf(capacity)
        );
        return allowed != null && allowed == 1L;
    }

    private boolean checkRedisSuccess(StringRedisTemplate stringRedisTemplate, String key, int maxCount, long windowSeconds) {
        if (maxCount == 0) {
            return true;
        }
        long now = clock.instant().getEpochSecond();
        List<String> values = stringRedisTemplate.opsForList().range(key, 0, -1);
        if (values == null || values.isEmpty()) {
            return true;
        }
        long recentCount = values.stream()
                .map(this::parseTimestamp)
                .filter(timestamp -> timestamp > 0 && now - timestamp < windowSeconds)
                .count();
        return recentCount < maxCount;
    }

    private void recordRedisSuccess(StringRedisTemplate stringRedisTemplate,
                                    String key,
                                    int maxCount,
                                    long windowSeconds) {
        // Match Go: retain only the timestamps that can affect the next limit check.
        stringRedisTemplate.opsForList().leftPush(key, String.valueOf(clock.instant().getEpochSecond()));
        stringRedisTemplate.opsForList().trim(key, 0, maxCount - 1L);
        stringRedisTemplate.expire(key, Duration.ofSeconds(windowSeconds));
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

    private ModelRequestRateLimitThreshold resolveThreshold(ModelRequestRateLimitProperties properties,
                                                            TokenContext tokenContext) {
        String groupName = resolveGroupName(tokenContext);
        Map<String, ModelRequestRateLimitThreshold> groupThresholds = properties.getGroupThresholds();
        if (groupName != null && groupThresholds.containsKey(groupName)) {
            return groupThresholds.get(groupName);
        }
        return new ModelRequestRateLimitThreshold(properties.getTotalMaxCount(), properties.getSuccessMaxCount());
    }

    private String resolveGroupName(TokenContext tokenContext) {
        String tokenGroup = normalizeGroupName(tokenContext.getTokenGroup());
        if (tokenGroup != null) {
            return tokenGroup;
        }
        return normalizeGroupName(tokenContext.getUserGroup());
    }

    private String normalizeGroupName(String groupName) {
        if (groupName == null || groupName.isBlank()) {
            return null;
        }
        return groupName.trim();
    }

    private String buildSuccessLimitMessage(int durationMinutes, int maxCount) {
        return "您已达到请求数限制：" + durationMinutes + "分钟内最多请求" + maxCount + "次";
    }

    private String buildTotalLimitMessage(int durationMinutes, int maxCount) {
        return "您已达到总请求数限制：" + durationMinutes + "分钟内最多请求" + maxCount + "次，包括失败次数，请检查您的请求是否正确";
    }

    private static DefaultRedisScript<Long> buildTokenBucketScript() {
        String script = "local key = KEYS[1]\n"
                + "local requested = tonumber(ARGV[1])\n"
                + "local rate = tonumber(ARGV[2])\n"
                + "local capacity = tonumber(ARGV[3])\n"
                + "local now = redis.call('TIME')\n"
                + "local nowInSeconds = tonumber(now[1])\n"
                + "local bucket = redis.call('HMGET', key, 'tokens', 'last_time')\n"
                + "local tokens = tonumber(bucket[1])\n"
                + "local lastTime = tonumber(bucket[2])\n"
                + "if not tokens or not lastTime then\n"
                + "  tokens = capacity\n"
                + "  lastTime = nowInSeconds\n"
                + "else\n"
                + "  local elapsed = nowInSeconds - lastTime\n"
                + "  tokens = math.min(capacity, tokens + elapsed * rate)\n"
                + "  lastTime = nowInSeconds\n"
                + "end\n"
                + "local allowed = 0\n"
                + "if tokens >= requested then\n"
                + "  tokens = tokens - requested\n"
                + "  allowed = 1\n"
                + "end\n"
                + "redis.call('HMSET', key, 'tokens', tokens, 'last_time', lastTime)\n"
                + "return allowed";
        DefaultRedisScript<Long> redisScript = new DefaultRedisScript<>();
        redisScript.setScriptText(script);
        redisScript.setResultType(Long.class);
        return redisScript;
    }
}
