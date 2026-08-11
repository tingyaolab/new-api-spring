package com.tingyao.ai.newapi.domain.payment.redemption;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionRedeemResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 编排兑换前延迟、主事务和提交后的充值日志。 */
@Service
public class RedemptionRedeemService {

    private static final Logger LOGGER = LoggerFactory.getLogger(RedemptionRedeemService.class);
    private static final String REDEEM_FAILED_MESSAGE = "Redemption failed, please try again later";

    private final RedemptionTransactionService redemptionTransactionService;
    private final RedemptionLogService redemptionLogService;
    private final RedemptionRandomDelayService redemptionRandomDelayService;

    public RedemptionRedeemService(RedemptionTransactionService redemptionTransactionService,
                                   RedemptionLogService redemptionLogService,
                                   RedemptionRandomDelayService redemptionRandomDelayService) {
        this.redemptionTransactionService = redemptionTransactionService;
        this.redemptionLogService = redemptionLogService;
        this.redemptionRandomDelayService = redemptionRandomDelayService;
    }

    public int redeem(String key, Integer userId) {
        try {
            if (key == null || key.isEmpty() || userId == null || userId <= 0) {
                throw redeemFailed();
            }

            redemptionRandomDelayService.sleepBeforeRedeem();
            RedemptionRedeemResult result = redemptionTransactionService.redeem(key, userId);
            recordSuccessLog(userId, result);
            return result.getQuota();
        } catch (BusinessException exception) {
            LOGGER.warn("Redemption rejected, userId={}", userId);
            throw redeemFailed();
        } catch (RuntimeException exception) {
            // 不在用户响应中暴露兑换码状态或持久化细节。
            LOGGER.error("Redemption failed, userId={}", userId, exception);
            throw redeemFailed();
        }
    }

    private BusinessException redeemFailed() {
        return new BusinessException(ErrorCode.BUSINESS_ERROR, REDEEM_FAILED_MESSAGE);
    }

    private void recordSuccessLog(Integer userId, RedemptionRedeemResult result) {
        try {
            // Go 在主事务提交后记录日志，日志失败不能撤销已到账的额度。
            redemptionLogService.recordRedeemed(userId, result.getRedemptionId(), result.getQuota());
        } catch (RuntimeException exception) {
            LOGGER.error("Failed to record redemption log, userId={}, redemptionId={}",
                    userId, result.getRedemptionId(), exception);
        }
    }
}
