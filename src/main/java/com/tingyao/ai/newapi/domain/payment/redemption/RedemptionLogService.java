package com.tingyao.ai.newapi.domain.payment.redemption;

import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettings;
import com.tingyao.ai.newapi.domain.billing.display.QuotaDisplayFormatter;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** 写入与 Go LogTypeTopup 等价的兑换成功日志。 */
@Service
public class RedemptionLogService {

    private static final int TOPUP_LOG_TYPE = 1;

    private final LogRepository logRepository;
    private final UserRepository userRepository;
    private final BillingDisplaySettingService billingDisplaySettingService;

    public RedemptionLogService(LogRepository logRepository,
                                UserRepository userRepository,
                                BillingDisplaySettingService billingDisplaySettingService) {
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.billingDisplaySettingService = billingDisplaySettingService;
    }

    public void recordRedeemed(Integer userId, Integer redemptionId, int quota) {
        LogEntity logEntity = new LogEntity();
        logEntity.setUserId(userId);
        logEntity.setUsername(userRepository.findById(userId).map(user -> user.getUsername()).orElse(""));
        logEntity.setTokenId(0);
        logEntity.setChannelId(0);
        logEntity.setType(TOPUP_LOG_TYPE);
        logEntity.setContent("通过兑换码充值 " + formatQuota(quota) + "，兑换码ID " + redemptionId);
        logEntity.setQuota(0);
        logEntity.setPromptTokens(0);
        logEntity.setCompletionTokens(0);
        logEntity.setUseTime(0);
        logEntity.setIsStream(false);
        logEntity.setCreatedAt(Instant.now().getEpochSecond());
        logRepository.insert(logEntity);
    }

    private String formatQuota(int quota) {
        BillingDisplaySettings settings = billingDisplaySettingService.getSettings();
        return QuotaDisplayFormatter.formatLogQuota(quota, settings);
    }
}
