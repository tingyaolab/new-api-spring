package com.tingyao.ai.newapi.domain.subscription.admin;

import com.tingyao.ai.newapi.domain.subscription.admin.model.SubscriptionResetResult;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Locale;

/** 记录管理员手工订阅额度重置的用户管理日志。 */
@Service
public class SubscriptionAdministrationLogService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SubscriptionAdministrationLogService.class);
    private static final int MANAGE_LOG_TYPE = 3;

    private final LogRepository logRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public SubscriptionAdministrationLogService(LogRepository logRepository,
                                                UserRepository userRepository,
                                                Clock clock) {
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    public void recordQuotaReset(SubscriptionResetResult result) {
        if (result == null || result.getResetCount() == 0) {
            return;
        }
        String content = String.format(Locale.ROOT,
                "Administrator reset subscription plan %s (ID: %d) quota",
                result.getPlanTitle(), result.getPlanId());
        for (Integer userId : result.getAffectedUserIds()) {
            recordUserLog(userId, content);
        }
    }

    private void recordUserLog(Integer userId, String content) {
        try {
            LogEntity logEntity = new LogEntity();
            logEntity.setUserId(userId);
            logEntity.setUsername(userRepository.findById(userId).map(user -> user.getUsername()).orElse(""));
            logEntity.setTokenId(0);
            logEntity.setChannelId(0);
            logEntity.setType(MANAGE_LOG_TYPE);
            logEntity.setContent(content);
            logEntity.setQuota(0);
            logEntity.setPromptTokens(0);
            logEntity.setCompletionTokens(0);
            logEntity.setUseTime(0);
            logEntity.setIsStream(false);
            logEntity.setCreatedAt(clock.instant().getEpochSecond());
            logRepository.insert(logEntity);
        } catch (RuntimeException exception) {
            // 日志失败不能回滚已提交的管理员重置。
            LOGGER.error("Failed to record subscription reset log, userId={}", userId, exception);
        }
    }
}
