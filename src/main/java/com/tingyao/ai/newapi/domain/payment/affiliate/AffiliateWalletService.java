package com.tingyao.ai.newapi.domain.payment.affiliate;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** 管理钱包邀请代码以及返利额度转入可用额度的流程。 */
@Service
public class AffiliateWalletService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AffiliateWalletService.class);

    private final AffiliateCodeGenerator affiliateCodeGenerator;
    private final BillingDisplaySettingService billingDisplaySettingService;
    private final PaymentComplianceService paymentComplianceService;
    private final UserRepository userRepository;

    public AffiliateWalletService(AffiliateCodeGenerator affiliateCodeGenerator,
                                  BillingDisplaySettingService billingDisplaySettingService,
                                  PaymentComplianceService paymentComplianceService,
                                  UserRepository userRepository) {
        this.affiliateCodeGenerator = affiliateCodeGenerator;
        this.billingDisplaySettingService = billingDisplaySettingService;
        this.paymentComplianceService = paymentComplianceService;
        this.userRepository = userRepository;
    }

    /** 空邀请码仅在查询时生成，保持 Go 的按需创建行为。 */
    public String getAffiliateCode(Integer userId) {
        UserEntity userEntity = loadUser(userId);
        if (userEntity.getAffCode() != null && !userEntity.getAffCode().isBlank()) {
            return userEntity.getAffCode();
        }

        String affiliateCode = affiliateCodeGenerator.generate();
        userEntity.setAffCode(affiliateCode);
        userRepository.update(userEntity);
        return affiliateCode;
    }

    /**
     * 以用户行锁保护返利额度与钱包额度的同额转移。
     * 不更新累计返利额度或邀请人数。
     */
    @Transactional
    public void transferAffiliateQuota(Integer userId, Integer requestedQuota) {
        paymentComplianceService.requireConfirmed();
        int transferQuota = requireTransferQuota(requestedQuota);
        verifyMinimumTransferQuota(transferQuota);

        // 与 Go 的 lockForUpdate(tx).First 保持同一锁定边界。
        UserEntity userEntity = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User not found"));
        int availableAffiliateQuota = valueOrZero(userEntity.getAffQuota());
        if (availableAffiliateQuota < transferQuota) {
            throw transferFailed("邀请额度不足！");
        }

        userEntity.setAffQuota(availableAffiliateQuota - transferQuota);
        userEntity.setQuota(valueOrZero(userEntity.getQuota()) + transferQuota);
        userRepository.update(userEntity);
        LOGGER.info("Affiliate quota transferred, userId={}, quota={}", userId, transferQuota);
    }

    private UserEntity loadUser(Integer userId) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User not found"));
    }

    private int requireTransferQuota(Integer requestedQuota) {
        if (requestedQuota == null || requestedQuota == 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Quota is required");
        }
        return requestedQuota;
    }

    private void verifyMinimumTransferQuota(int transferQuota) {
        BigDecimal minimumQuota = BigDecimal.valueOf(billingDisplaySettingService.getSettings().getQuotaPerUnit());
        if (BigDecimal.valueOf(transferQuota).compareTo(minimumQuota) < 0) {
            throw transferFailed("转移额度最小为" + minimumQuota.toPlainString() + "！");
        }
    }

    private BusinessException transferFailed(String reason) {
        return new BusinessException(ErrorCode.BUSINESS_ERROR, "转移失败：" + reason);
    }

    private int valueOrZero(Integer value) {
        return value == null ? 0 : value;
    }
}
