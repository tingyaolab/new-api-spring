package com.tingyao.ai.newapi.domain.billing.notification;

import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.funding.FundingSource;
import com.tingyao.ai.newapi.domain.billing.funding.SubscriptionFundingSource;
import com.tingyao.ai.newapi.domain.notification.NotificationSettingsParser;
import com.tingyao.ai.newapi.domain.notification.UserNotificationService;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionPreConsumeResult;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class BillingQuotaWarningService {

    private static final Logger log = LoggerFactory.getLogger(BillingQuotaWarningService.class);
    private static final String OPTION_QUOTA_REMIND_THRESHOLD = "QuotaRemindThreshold";
    private static final String NOTIFICATION_TYPE_QUOTA_EXCEED = "quota_exceed";
    private static final int DEFAULT_THRESHOLD = 1000;

    private final OptionService optionService;
    private final UserRepository userRepository;
    private final NotificationSettingsParser notificationSettingsParser;
    private final UserNotificationService userNotificationService;

    public BillingQuotaWarningService(OptionService optionService,
                                      UserRepository userRepository,
                                      NotificationSettingsParser notificationSettingsParser,
                                      UserNotificationService userNotificationService) {
        this.optionService = optionService;
        this.userRepository = userRepository;
        this.notificationSettingsParser = notificationSettingsParser;
        this.userNotificationService = userNotificationService;
    }

    /** 结算完成后检查冻结资金源对应的余额。 */
    public void notifyIfQuotaIsLow(BillingSession billingSession) {
        if (billingSession == null || billingSession.getActualQuota() == 0) {
            return;
        }
        try {
            UserEntity userEntity = userRepository.findById(billingSession.getUserId()).orElse(null);
            if (userEntity == null) {
                return;
            }
            int threshold = resolveThreshold(userEntity.getSetting());
            if (threshold <= 0) {
                return;
            }
            long remainingQuota = resolveRemainingQuota(billingSession, userEntity);
            if (remainingQuota < threshold) {
                publishQuotaWarning(userEntity.getId(), remainingQuota);
            }
        } catch (RuntimeException exception) {
            // 通知失败不得回滚已完成的资金结算。
            log.warn("Quota warning dispatch skipped, userId={}, reason={}",
                    billingSession.getUserId(), exception.getMessage());
        }
    }

    private long resolveRemainingQuota(BillingSession billingSession, UserEntity userEntity) {
        FundingSource fundingSource = billingSession.getFundingSource();
        if (fundingSource instanceof SubscriptionFundingSource subscriptionFundingSource) {
            return resolveSubscriptionRemainingQuota(billingSession, subscriptionFundingSource);
        }
        return safeQuota(userEntity.getQuota());
    }

    private long resolveSubscriptionRemainingQuota(BillingSession billingSession,
                                                   SubscriptionFundingSource subscriptionFundingSource) {
        SubscriptionPreConsumeResult result = subscriptionFundingSource.getPreConsumeResult();
        // 无限订阅没有可比较的总额度，不发送低额度提醒。
        if (result == null || result.getAmountTotal() <= 0) {
            return Long.MAX_VALUE;
        }
        // 订阅服务已保存预扣后的用量，结算只需补齐实际差额。
        long settlementDelta = (long) billingSession.getActualQuota()
                - billingSession.getSnapshot().getReservedQuota();
        long amountUsed = Math.max(result.getAmountUsedAfter() + settlementDelta, 0L);
        return Math.max(result.getAmountTotal() - amountUsed, 0L);
    }

    private int resolveThreshold(String userSetting) {
        int configuredThreshold = notificationSettingsParser.parse(userSetting).getQuotaWarningThreshold();
        // 用户未设置或设置为零时回退到全局阈值。
        return configuredThreshold == 0 ? readGlobalThreshold() : configuredThreshold;
    }

    private int readGlobalThreshold() {
        // 配置异常时回退默认值，提醒链路不能影响已完成结算。
        Optional<String> value = optionService.getValue(OPTION_QUOTA_REMIND_THRESHOLD);
        if (value.isEmpty()) {
            return DEFAULT_THRESHOLD;
        }
        try {
            return Integer.parseInt(value.get().trim());
        } catch (NumberFormatException exception) {
            return DEFAULT_THRESHOLD;
        }
    }

    private void publishQuotaWarning(Integer userId, long remainingQuota) {
        String title = "Quota is running low";
        String content = "Remaining quota: " + remainingQuota;
        userNotificationService.notifyUser(new UserNotificationMessage(
                userId, NOTIFICATION_TYPE_QUOTA_EXCEED, title, content));
    }

    private long safeQuota(Integer quota) {
        return quota == null ? 0L : quota;
    }
}
