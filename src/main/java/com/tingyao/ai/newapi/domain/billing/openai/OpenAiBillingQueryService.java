package com.tingyao.ai.newapi.domain.billing.openai;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplayConstants;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettings;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class OpenAiBillingQueryService {

    private final BillingDisplaySettingService billingDisplaySettingService;
    private final UserRepository userRepository;

    public OpenAiBillingQueryService(BillingDisplaySettingService billingDisplaySettingService,
                                     UserRepository userRepository) {
        this.billingDisplaySettingService = billingDisplaySettingService;
        this.userRepository = userRepository;
    }

    public Map<String, Object> buildSubscriptionResponse(TokenContext tokenContext) {
        BillingDisplaySettings settings = billingDisplaySettingService.getSettings();
        BillingQuotaSnapshot quotaSnapshot = resolveQuotaSnapshot(tokenContext, settings);

        double amount = quotaSnapshot.isUnlimitedQuota()
                ? BillingDisplayConstants.UNLIMITED_AMOUNT
                : calculateAmount(quotaSnapshot.getTotalQuota(), settings);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("object", "billing_subscription");
        response.put("has_payment_method", true);
        response.put("soft_limit_usd", roundAmount(amount));
        response.put("hard_limit_usd", roundAmount(amount));
        response.put("system_hard_limit_usd", roundAmount(amount));
        response.put("access_until", quotaSnapshot.getAccessUntil());
        return response;
    }

    public Map<String, Object> buildUsageResponse(TokenContext tokenContext) {
        BillingDisplaySettings settings = billingDisplaySettingService.getSettings();
        BillingQuotaSnapshot quotaSnapshot = resolveQuotaSnapshot(tokenContext, settings);

        double amount = calculateAmount(quotaSnapshot.getUsedQuota(), settings);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("object", "list");
        response.put("total_usage", roundAmount(amount * 100D));
        return response;
    }

    private BillingQuotaSnapshot resolveQuotaSnapshot(TokenContext tokenContext, BillingDisplaySettings settings) {
        if (settings.isDisplayTokenStatEnabled()) {
            return new BillingQuotaSnapshot(
                    safeQuota(tokenContext.getRemainQuota()),
                    safeQuota(tokenContext.getUsedQuota()),
                    normalizeAccessUntil(tokenContext.getExpiredTime()),
                    tokenContext.isUnlimitedQuota()
            );
        }

        UserEntity userEntity = userRepository.findById(tokenContext.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "User quota information is not available"));
        return new BillingQuotaSnapshot(
                safeQuota(userEntity.getQuota()),
                safeQuota(userEntity.getUsedQuota()),
                0L,
                false
        );
    }

    private double calculateAmount(int quota, BillingDisplaySettings settings) {
        return switch (settings.getQuotaDisplayType()) {
            case BillingDisplayConstants.DISPLAY_TYPE_CNY ->
                    quota / settings.getQuotaPerUnit() * settings.getUsdExchangeRate();
            case BillingDisplayConstants.DISPLAY_TYPE_TOKENS -> quota;
            default -> quota / settings.getQuotaPerUnit();
        };
    }

    private double roundAmount(double amount) {
        return BigDecimal.valueOf(amount)
                .setScale(4, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private int safeQuota(Integer value) {
        return value == null ? 0 : value;
    }

    private long normalizeAccessUntil(long expiredTime) {
        return expiredTime <= 0 ? 0L : expiredTime;
    }

    private static class BillingQuotaSnapshot {

        private final int remainQuota;
        private final int usedQuota;
        private final long accessUntil;
        private final boolean unlimitedQuota;

        private BillingQuotaSnapshot(int remainQuota, int usedQuota, long accessUntil, boolean unlimitedQuota) {
            this.remainQuota = remainQuota;
            this.usedQuota = usedQuota;
            this.accessUntil = accessUntil;
            this.unlimitedQuota = unlimitedQuota;
        }

        public int getTotalQuota() {
            return remainQuota + usedQuota;
        }

        public int getUsedQuota() {
            return usedQuota;
        }

        public long getAccessUntil() {
            return accessUntil;
        }

        public boolean isUnlimitedQuota() {
            return unlimitedQuota;
        }
    }
}
