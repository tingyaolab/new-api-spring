package com.tingyao.ai.newapi.domain.subscription.payment;

import com.tingyao.ai.newapi.domain.subscription.payment.model.SubscriptionBalancePurchaseResult;
import com.tingyao.ai.newapi.domain.subscription.payment.model.SubscriptionCompletionResult;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Locale;

/** 写入与 Go LogTypeTopup 等价的订阅购买日志。 */
@Service
public class SubscriptionPurchaseLogService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SubscriptionPurchaseLogService.class);
    private static final int TOPUP_LOG_TYPE = 1;

    private final LogRepository logRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public SubscriptionPurchaseLogService(LogRepository logRepository,
                                          UserRepository userRepository,
                                          Clock clock) {
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    public void recordMockCompletion(SubscriptionCompletionResult result) {
        recordOrderCompletion(result);
    }

    /** Epay 与 Mock 的成功购买沿用 Go 相同日志内容。 */
    public void recordOrderCompletion(SubscriptionCompletionResult result) {
        String content = String.format(Locale.ROOT,
                "订阅购买成功，套餐: %s，支付金额: %.2f，支付方式: %s",
                result.getPlanTitle(), result.getMoney(), result.getPaymentMethod());
        insertLog(result.getUserId(), content);
    }

    public void recordBalancePurchase(SubscriptionBalancePurchaseResult result) {
        String content = String.format(Locale.ROOT,
                "使用余额购买订阅成功，套餐: %s，支付金额: %.2f，扣除额度: %d",
                result.getPlanTitle(), result.getMoney(), result.getChargedQuota());
        insertLog(result.getUserId(), content);
    }

    private void insertLog(Integer userId, String content) {
        try {
            LogEntity logEntity = new LogEntity();
            logEntity.setUserId(userId);
            logEntity.setUsername(userRepository.findById(userId).map(user -> user.getUsername()).orElse(""));
            logEntity.setTokenId(0);
            logEntity.setChannelId(0);
            logEntity.setType(TOPUP_LOG_TYPE);
            logEntity.setContent(content);
            logEntity.setQuota(0);
            logEntity.setPromptTokens(0);
            logEntity.setCompletionTokens(0);
            logEntity.setUseTime(0);
            logEntity.setIsStream(false);
            logEntity.setCreatedAt(clock.instant().getEpochSecond());
            logRepository.insert(logEntity);
        } catch (RuntimeException exception) {
            // Go 的 RecordLog 不会让已完成的购买因日志失败而回滚。
            LOGGER.error("Failed to record subscription purchase log, userId={}", userId, exception);
        }
    }
}
