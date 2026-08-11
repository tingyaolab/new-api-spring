package com.tingyao.ai.newapi.domain.task.billing;

import com.tingyao.ai.newapi.domain.billing.accounting.WalletFundingService;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionFundingService;
import com.tingyao.ai.newapi.domain.task.model.TaskPrivateData;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TaskFundingAdjustmentService {

    private static final Logger log = LoggerFactory.getLogger(TaskFundingAdjustmentService.class);
    private static final String BILLING_SOURCE_SUBSCRIPTION = "subscription";

    private final WalletFundingService walletFundingService;
    private final SubscriptionFundingService subscriptionFundingService;
    private final TokenRepository tokenRepository;

    public TaskFundingAdjustmentService(WalletFundingService walletFundingService,
                                        SubscriptionFundingService subscriptionFundingService,
                                        TokenRepository tokenRepository) {
        this.walletFundingService = walletFundingService;
        this.subscriptionFundingService = subscriptionFundingService;
        this.tokenRepository = tokenRepository;
    }

    /** delta 为正表示补扣，为负表示退还。 */
    public void adjust(TaskEntity task, TaskPrivateData privateData, int delta) {
        if (delta == 0) {
            return;
        }
        if (isSubscription(privateData)) {
            // 订阅余额由订阅记录维护，不能经由钱包余额接口调整。
            subscriptionFundingService.postConsumeUserSubscriptionDelta(
                    privateData.getSubscriptionId(), delta);
            adjustSubscriptionTokenQuota(privateData.getTokenId(), delta, task.getTaskId());
            return;
        }
        if (delta > 0) {
            // 钱包服务会同步维护用户和令牌的已用额度。
            walletFundingService.reserve(task.getUserId(), positiveTokenId(privateData.getTokenId()), delta);
        } else {
            walletFundingService.refund(task.getUserId(), positiveTokenId(privateData.getTokenId()), -delta);
        }
    }

    private void adjustSubscriptionTokenQuota(Integer tokenId, int delta, String taskId) {
        if (positiveTokenId(tokenId) == null) {
            return;
        }
        boolean adjusted = delta > 0
                ? tokenRepository.reserveQuota(tokenId, delta)
                : tokenRepository.refundQuota(tokenId, -delta);
        // Go 在令牌已删除或额度调整失败时仅告警，不回滚已完成的订阅调整。
        if (!adjusted) {
            log.warn("Task token quota adjustment skipped, taskId={}, tokenId={}, delta={}",
                    taskId, tokenId, delta);
        }
    }

    private boolean isSubscription(TaskPrivateData privateData) {
        return BILLING_SOURCE_SUBSCRIPTION.equals(privateData.getBillingSource())
                && privateData.getSubscriptionId() != null
                && privateData.getSubscriptionId() > 0;
    }

    private Integer positiveTokenId(Integer tokenId) {
        return tokenId != null && tokenId > 0 ? tokenId : null;
    }
}
