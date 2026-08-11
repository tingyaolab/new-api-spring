package com.tingyao.ai.newapi.domain.payment.redemption;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionRedeemResult;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionStatus;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.entity.RedemptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.repository.RedemptionRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** 仅承载兑换码状态和额度更新的本地事务。 */
@Service
public class RedemptionTransactionService {

    private final RedemptionRepository redemptionRepository;
    private final UserRepository userRepository;

    public RedemptionTransactionService(RedemptionRepository redemptionRepository,
                                        UserRepository userRepository) {
        this.redemptionRepository = redemptionRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public RedemptionRedeemResult redeem(String key, Integer userId) {
        ensurePersistenceAvailable();
        RedemptionEntity redemptionEntity = redemptionRepository.findActiveByKeyForUpdate(key)
                .orElseThrow(this::redeemFailed);
        if (!Integer.valueOf(RedemptionStatus.ENABLED).equals(redemptionEntity.getStatus())) {
            throw redeemFailed();
        }

        long now = Instant.now().getEpochSecond();
        if (redemptionEntity.getExpiredTime() != null
                && redemptionEntity.getExpiredTime() != 0L
                && redemptionEntity.getExpiredTime() < now) {
            throw redeemFailed();
        }

        // 条件更新补足行锁，在弱锁或锁竞争场景也只允许一个请求入账。
        if (!redemptionRepository.markEnabledUsed(redemptionEntity.getId(), userId, now)) {
            throw redeemFailed();
        }
        int quota = redemptionEntity.getQuota() == null ? 0 : redemptionEntity.getQuota();
        if (!userRepository.adjustQuota(userId, quota)) {
            throw redeemFailed();
        }
        return new RedemptionRedeemResult(redemptionEntity.getId(), quota);
    }

    private void ensurePersistenceAvailable() {
        if (redemptionRepository.isPersistenceAvailable() && userRepository.isPersistenceAvailable()) {
            return;
        }
        throw redeemFailed();
    }

    private BusinessException redeemFailed() {
        return new BusinessException(ErrorCode.BUSINESS_ERROR, "Redemption failed, please try again later");
    }
}
