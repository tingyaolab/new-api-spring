package com.tingyao.ai.newapi.domain.billing.trust;

import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

@Service
public class BillingTrustPolicy {

    private static final BigDecimal TRUST_QUOTA_MULTIPLIER = BigDecimal.TEN;

    private final UserRepository userRepository;
    private final TokenRepository tokenRepository;

    public BillingTrustPolicy(UserRepository userRepository, TokenRepository tokenRepository) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
    }

    /** 仅同步钱包请求可按 Go 规则跳过预扣。 */
    public boolean shouldBypassWalletPreConsume(BillingReserveRequest request,
                                                 BigDecimal quotaPerUnit,
                                                 boolean forcePreConsume) {
        if (forcePreConsume || request == null || request.getUserId() == null || request.getTokenId() == null) {
            return false;
        }
        int trustQuota = resolveTrustQuota(quotaPerUnit);
        if (trustQuota <= 0) {
            return false;
        }
        UserEntity userEntity = userRepository.findById(request.getUserId()).orElse(null);
        // Go 使用严格大于，余额恰好等于阈值时仍要正常预扣。
        if (userEntity == null || safeQuota(userEntity.getQuota()) <= trustQuota) {
            return false;
        }
        TokenEntity tokenEntity = tokenRepository.findByIdAndUserId(request.getTokenId(), request.getUserId()).orElse(null);
        return tokenEntity != null && (Boolean.TRUE.equals(tokenEntity.getUnlimitedQuota())
                || safeQuota(tokenEntity.getRemainQuota()) > trustQuota);
    }

    private int resolveTrustQuota(BigDecimal quotaPerUnit) {
        if (quotaPerUnit == null || quotaPerUnit.signum() <= 0) {
            return 0;
        }
        try {
            // 溢出或非整数配置均关闭旁路，避免放大计费风险。
            return quotaPerUnit.multiply(TRUST_QUOTA_MULTIPLIER)
                    .setScale(0, RoundingMode.DOWN)
                    .intValueExact();
        } catch (ArithmeticException exception) {
            return 0;
        }
    }

    private int safeQuota(Integer quota) {
        return quota == null ? 0 : quota;
    }
}
