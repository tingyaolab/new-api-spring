package com.tingyao.ai.newapi.domain.user.registration;

import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettings;
import com.tingyao.ai.newapi.domain.billing.display.QuotaDisplayFormatter;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.user.registration.model.RegistrationSettings;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/** 执行 Go User.finishInsert 中提交后的奖励与审计日志。 */
@Service
public class UserRegistrationRewardService {

    private static final Logger log = LoggerFactory.getLogger(UserRegistrationRewardService.class);
    private static final int LOG_TYPE_SYSTEM = 4;

    private final UserRepository userRepository;
    private final LogRepository logRepository;
    private final PaymentComplianceService paymentComplianceService;
    private final BillingDisplaySettingService billingDisplaySettingService;
    private final Clock clock;

    public UserRegistrationRewardService(UserRepository userRepository,
                                         LogRepository logRepository,
                                         PaymentComplianceService paymentComplianceService,
                                         BillingDisplaySettingService billingDisplaySettingService,
                                         Clock clock) {
        this.userRepository = userRepository;
        this.logRepository = logRepository;
        this.paymentComplianceService = paymentComplianceService;
        this.billingDisplaySettingService = billingDisplaySettingService;
        this.clock = clock;
    }

    /** 后置失败不回滚已创建用户，与 Go finishInsert 忽略奖励错误的行为一致。 */
    public void applyRewards(UserEntity registeredUser, int inviterId, RegistrationSettings settings) {
        // 新用户赠送不依赖支付合规确认。
        if (settings.getQuotaForNewUser() > 0) {
            recordSystemLog(registeredUser, "新用户注册赠送 " + formatQuota(settings.getQuotaForNewUser()));
        }
        if (inviterId == 0 || !paymentComplianceService.isConfirmed()) {
            return;
        }

        // 邀请双方奖励必须同时满足邀请码存在与合规已确认。
        applyInviteeReward(registeredUser, settings.getQuotaForInvitee());
        applyInviterReward(inviterId, settings.getQuotaForInviter());
    }

    private void applyInviteeReward(UserEntity registeredUser, int quotaForInvitee) {
        if (quotaForInvitee <= 0) {
            return;
        }
        try {
            userRepository.increaseQuota(registeredUser.getId(), quotaForInvitee);
            // Go 即使额度更新返回错误也会继续写入审计日志。
            recordSystemLog(registeredUser, "使用邀请码赠送 " + formatQuota(quotaForInvitee));
        } catch (RuntimeException exception) {
            log.warn("Invitee registration reward failed, userId={}", registeredUser.getId(), exception);
        }
    }

    private void applyInviterReward(int inviterId, int quotaForInviter) {
        if (quotaForInviter <= 0) {
            return;
        }
        try {
            UserEntity inviter = userRepository.findById(inviterId).orElse(null);
            if (inviter == null) {
                return;
            }
            // 邀请额度只进入 aff_* 账户，不能直接增加钱包余额。
            recordSystemLog(inviter, "邀请用户赠送 " + formatQuota(quotaForInviter));
            inviter.setAffCount(valueOrZero(inviter.getAffCount()) + 1);
            inviter.setAffQuota(valueOrZero(inviter.getAffQuota()) + quotaForInviter);
            inviter.setAffHistory(valueOrZero(inviter.getAffHistory()) + quotaForInviter);
            userRepository.update(inviter);
        } catch (RuntimeException exception) {
            log.warn("Inviter registration reward failed, inviterId={}", inviterId, exception);
        }
    }

    private void recordSystemLog(UserEntity userEntity, String content) {
        LogEntity logEntity = new LogEntity();
        logEntity.setUserId(userEntity.getId());
        logEntity.setTokenId(0);
        logEntity.setChannelId(0);
        logEntity.setType(LOG_TYPE_SYSTEM);
        logEntity.setUsername(userEntity.getUsername());
        logEntity.setContent(content);
        logEntity.setQuota(0);
        logEntity.setPromptTokens(0);
        logEntity.setCompletionTokens(0);
        logEntity.setUseTime(0);
        logEntity.setIsStream(false);
        logEntity.setCreatedAt(Instant.now(clock).getEpochSecond());
        logRepository.insert(logEntity);
    }

    private String formatQuota(int quota) {
        BillingDisplaySettings settings = billingDisplaySettingService.getSettings();
        return QuotaDisplayFormatter.formatLogQuota(quota, settings);
    }

    private int valueOrZero(Integer value) {
        return value == null ? 0 : value;
    }
}
