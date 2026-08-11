package com.tingyao.ai.newapi.domain.subscription;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPreConsumeRecordEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPlanRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.SubscriptionPreConsumeRecordRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.repository.UserSubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

@Service
public class SubscriptionFundingService {

    private static final String STATUS_CONSUMED = "consumed";
    private static final String STATUS_REFUNDED = "refunded";

    private final UserSubscriptionRepository userSubscriptionRepository;
    private final SubscriptionPreConsumeRecordRepository preConsumeRecordRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final Clock clock;

    public SubscriptionFundingService(UserSubscriptionRepository userSubscriptionRepository,
                                      SubscriptionPreConsumeRecordRepository preConsumeRecordRepository,
                                      SubscriptionPlanRepository subscriptionPlanRepository,
                                      Clock clock) {
        this.userSubscriptionRepository = userSubscriptionRepository;
        this.preConsumeRecordRepository = preConsumeRecordRepository;
        this.subscriptionPlanRepository = subscriptionPlanRepository;
        this.clock = clock;
    }

    public boolean hasActiveUserSubscription(Integer userId) {
        return userSubscriptionRepository.hasActiveSubscription(userId, currentEpochSecond());
    }

    public boolean activeSubscriptionsAllowWalletOverflow(Integer userId) {
        return userSubscriptionRepository.activeSubscriptionsAllowWalletOverflow(userId, currentEpochSecond());
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public SubscriptionPreConsumeResult preConsumeUserSubscription(String requestId,
                                                                   Integer userId,
                                                                   String modelName,
                                                                   long amount) {
        validatePreConsumeRequest(requestId, userId, amount);
        Optional<SubscriptionPreConsumeRecordEntity> existingRecord = preConsumeRecordRepository.findByRequestIdForUpdate(requestId);
        if (existingRecord.isPresent()) {
            return buildResultFromExistingRecord(existingRecord.get());
        }

        long now = currentEpochSecond();
        List<UserSubscriptionEntity> activeSubscriptions = userSubscriptionRepository.findActiveForUpdate(userId, now);
        if (activeSubscriptions.isEmpty()) {
            // 与 Go 保持一致，区分未订阅和订阅额度耗尽。
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "No active subscription");
        }
        for (UserSubscriptionEntity subscription : activeSubscriptions) {
            if (!canReserve(subscription, amount)) {
                continue;
            }
            if (userSubscriptionRepository.reserveAmount(subscription.getId(), amount, now)) {
                long amountUsedAfter = safeLong(subscription.getAmountUsed()) + amount;
                insertPreConsumeRecord(requestId, userId, subscription.getId(), amount, now);
                return buildResult(subscription, amount, amountUsedAfter);
            }
        }
        throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Subscription quota is insufficient");
    }

    @Transactional
    public void postConsumeUserSubscriptionDelta(Integer userSubscriptionId, long delta) {
        if (delta == 0) {
            return;
        }
        if (userSubscriptionId == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "User subscription id is required");
        }
        boolean adjusted = userSubscriptionRepository.adjustAmount(userSubscriptionId, delta, currentEpochSecond());
        if (!adjusted) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Subscription quota adjustment failed");
        }
    }

    @Transactional
    public void refundSubscriptionPreConsume(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Subscription request id is required");
        }
        Optional<SubscriptionPreConsumeRecordEntity> existingRecord = preConsumeRecordRepository.findByRequestIdForUpdate(requestId.trim());
        if (existingRecord.isEmpty()) {
            return;
        }
        SubscriptionPreConsumeRecordEntity record = existingRecord.get();
        if (STATUS_REFUNDED.equals(record.getStatus())) {
            return;
        }
        long preConsumed = safeLong(record.getPreConsumed());
        if (preConsumed > 0) {
            postConsumeUserSubscriptionDelta(record.getUserSubscriptionId(), -preConsumed);
        }
        preConsumeRecordRepository.markRefunded(record.getId(), currentEpochSecond());
    }

    private void validatePreConsumeRequest(String requestId, Integer userId, long amount) {
        if (requestId == null || requestId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Subscription request id is required");
        }
        if (userId == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Subscription user id is required");
        }
        if (amount <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Subscription pre-consume amount must be positive");
        }
    }

    private SubscriptionPreConsumeResult buildResultFromExistingRecord(SubscriptionPreConsumeRecordEntity record) {
        if (STATUS_REFUNDED.equals(record.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Subscription pre-consume record is already refunded");
        }
        UserSubscriptionEntity subscription = userSubscriptionRepository.findById(record.getUserSubscriptionId())
                .orElseThrow(() -> new BusinessException(ErrorCode.BUSINESS_ERROR, "User subscription is not found"));
        return buildResult(subscription, safeLong(record.getPreConsumed()), safeLong(subscription.getAmountUsed()));
    }

    private void insertPreConsumeRecord(String requestId, Integer userId, Integer userSubscriptionId, long amount, long now) {
        SubscriptionPreConsumeRecordEntity record = new SubscriptionPreConsumeRecordEntity();
        record.setRequestId(requestId.trim());
        record.setUserId(userId);
        record.setUserSubscriptionId(userSubscriptionId);
        record.setPreConsumed(amount);
        record.setStatus(STATUS_CONSUMED);
        record.setCreatedAt(now);
        record.setUpdatedAt(now);
        preConsumeRecordRepository.insert(record);
    }

    private SubscriptionPreConsumeResult buildResult(UserSubscriptionEntity subscription, long preConsumed, long amountUsedAfter) {
        SubscriptionPlanEntity plan = subscriptionPlanRepository.findById(subscription.getPlanId()).orElse(null);
        String planTitle = plan == null ? "" : plan.getTitle();
        return new SubscriptionPreConsumeResult(
                subscription.getId(),
                preConsumed,
                safeLong(subscription.getAmountTotal()),
                amountUsedAfter,
                subscription.getPlanId(),
                planTitle
        );
    }

    private boolean canReserve(UserSubscriptionEntity subscription, long amount) {
        long amountTotal = safeLong(subscription.getAmountTotal());
        if (amountTotal == 0) {
            return true;
        }
        long amountUsed = safeLong(subscription.getAmountUsed());
        return amountTotal - amountUsed >= amount;
    }

    private long safeLong(Long value) {
        return value == null ? 0L : value;
    }

    private long currentEpochSecond() {
        return clock.instant().getEpochSecond();
    }
}
