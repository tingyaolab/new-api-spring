package com.tingyao.ai.newapi.domain.subscription.self;

import com.tingyao.ai.newapi.domain.billing.funding.BillingFundingPreference;
import com.tingyao.ai.newapi.domain.billing.funding.BillingPreferenceService;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/** 编排当前用户的订阅状态与计费偏好。 */
@Service
public class SubscriptionSelfService {

    private final BillingPreferenceService billingPreferenceService;
    private final UserSubscriptionRepository userSubscriptionRepository;

    public SubscriptionSelfService(BillingPreferenceService billingPreferenceService,
                                   UserSubscriptionRepository userSubscriptionRepository) {
        this.billingPreferenceService = billingPreferenceService;
        this.userSubscriptionRepository = userSubscriptionRepository;
    }

    public SubscriptionSelfResult getSelf(Integer userId) {
        BillingFundingPreference preference = billingPreferenceService.resolvePreference(userId);
        List<UserSubscriptionEntity> allSubscriptions = loadAllSubscriptions(userId);
        List<UserSubscriptionEntity> activeSubscriptions = loadActiveSubscriptions(userId);
        return new SubscriptionSelfResult(preference, activeSubscriptions, allSubscriptions);
    }

    public BillingFundingPreference updatePreference(Integer userId, String value) {
        return billingPreferenceService.updatePreference(userId, value);
    }

    private List<UserSubscriptionEntity> loadAllSubscriptions(Integer userId) {
        try {
            return userSubscriptionRepository.findAllByUserId(userId);
        } catch (RuntimeException exception) {
            // Go 自助查询会吞掉订阅列表读取错误并返回空数组。
            return List.of();
        }
    }

    private List<UserSubscriptionEntity> loadActiveSubscriptions(Integer userId) {
        try {
            return userSubscriptionRepository.findAllActiveByUserId(userId, Instant.now().getEpochSecond());
        } catch (RuntimeException exception) {
            // 两个列表独立查询，单个失败不影响另一个列表。
            return List.of();
        }
    }
}
