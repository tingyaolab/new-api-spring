package com.tingyao.ai.newapi.domain.billing.accounting;

import java.math.BigDecimal;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.billing.calculation.ToolSurchargeService;
import com.tingyao.ai.newapi.domain.billing.funding.BillingFundingSelector;
import com.tingyao.ai.newapi.domain.billing.funding.FundingSource;
import com.tingyao.ai.newapi.domain.billing.funding.SubscriptionFundingSource;
import com.tingyao.ai.newapi.domain.billing.model.BillingFundingReservation;
import com.tingyao.ai.newapi.domain.billing.model.BillingRatioSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.TaskBillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.model.TieredTokenUsage;
import com.tingyao.ai.newapi.domain.billing.model.TieredExpressionOutcome;
import com.tingyao.ai.newapi.domain.billing.notification.BillingQuotaWarningService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class BillingSessionService {

    private static final Logger log = LoggerFactory.getLogger(BillingSessionService.class);

    private final BillingQuotaCalculator billingQuotaCalculator;
    private final BillingRatioService billingRatioService;
    private final WalletFundingService walletFundingService;
    private final BillingFundingSelector billingFundingSelector;
    private final ToolSurchargeService toolSurchargeService;
    private final TieredExpressionEvaluator tieredExpressionEvaluator;
    private final TokenQuotaService tokenQuotaService;
    private final BillingQuotaWarningService billingQuotaWarningService;

    public BillingSessionService(BillingQuotaCalculator billingQuotaCalculator,
                                 BillingRatioService billingRatioService,
                                 WalletFundingService walletFundingService,
                                 BillingFundingSelector billingFundingSelector,
                                 ToolSurchargeService toolSurchargeService,
                                 TieredExpressionEvaluator tieredExpressionEvaluator,
                                 TokenQuotaService tokenQuotaService,
                                 BillingQuotaWarningService billingQuotaWarningService) {
        this.billingQuotaCalculator = billingQuotaCalculator;
        this.billingRatioService = billingRatioService;
        this.walletFundingService = walletFundingService;
        this.billingFundingSelector = billingFundingSelector;
        this.toolSurchargeService = toolSurchargeService;
        this.tieredExpressionEvaluator = tieredExpressionEvaluator;
        this.tokenQuotaService = tokenQuotaService;
        this.billingQuotaWarningService = billingQuotaWarningService;
    }

    @Transactional
    public BillingSession reserve(BillingReserveRequest request) {
        validateReserveRequest(request);
        validateFixedPriceMultiplier(request.getFixedPriceMultiplier());
        BillingRatioSnapshot ratioSnapshot = billingRatioService.resolve(request.getModelName(), request.getGroup());
        TieredExpressionOutcome estimatedOutcome = null;
        int reservedQuota;
        if (ratioSnapshot.isUseTieredExpression()) {
            estimatedOutcome = calculateTieredEstimate(ratioSnapshot, request);
            reservedQuota = billingQuotaCalculator.quotaFromDecimal(estimatedOutcome.getValue());
        } else if (ratioSnapshot.isUsePrice()) {
            reservedQuota = billingQuotaCalculator.calculateFeeQuota(
                    ratioSnapshot.getModelPrice().multiply(request.getFixedPriceMultiplier()),
                    ratioSnapshot.getGroupRatio(), ratioSnapshot.getQuotaPerUnit());
        } else {
            reservedQuota = billingQuotaCalculator.calculatePreConsumedTextQuota(
                    request.getPromptTokens(), request.getMaxTokens(),
                    ratioSnapshot.getModelRatio(), ratioSnapshot.getGroupRatio());
        }
        int toolCallSurchargeQuota = toolSurchargeService.calculateWebSearchPreviewSurcharge(
                request.getModelName(),
                request.getWebSearchPreviewCallCount(),
                ratioSnapshot.getGroupRatio(),
                ratioSnapshot.getQuotaPerUnit()
        );
        BillingFundingReservation fundingReservation = billingFundingSelector.reserveWithTrust(
                request, reservedQuota, ratioSnapshot.getQuotaPerUnit(), false);
        FundingSource fundingSource = fundingReservation.getFundingSource();
        int frozenReservedQuota = fundingSource.preConsumedAmount();
        BillingSnapshot snapshot = new BillingSnapshot(
                request.getModelName().trim(),
                request.getGroup().trim(),
                request.getChannelType(),
                request.getPromptTokens(),
                request.getMaxTokens(),
                ratioSnapshot.getModelRatio(),
                ratioSnapshot.getGroupRatio(),
                ratioSnapshot.getCompletionRatio(),
                ratioSnapshot.getCacheRatio(),
                ratioSnapshot.getCacheCreationRatio(),
                ratioSnapshot.getCacheCreation5mRatio(),
                ratioSnapshot.getCacheCreation1hRatio(),
                ratioSnapshot.getImageRatio(),
                ratioSnapshot.getInputAudioPricePerMillionTokens(),
                ratioSnapshot.getAudioRatio(),
                ratioSnapshot.getAudioCompletionRatio(),
                ratioSnapshot.isAudioRatioConfigured(),
                ratioSnapshot.isAudioCompletionRatioConfigured(),
                ratioSnapshot.isUsePrice(),
                ratioSnapshot.getModelPrice(),
                ratioSnapshot.isUseTieredExpression(),
                ratioSnapshot.getTieredExpression(),
                toolCallSurchargeQuota,
                ratioSnapshot.getQuotaPerUnit(),
                frozenReservedQuota,
                fundingReservation.isTrustQuotaBypassed()
        );
        return new BillingSession(
                request.getUserId(), request.getTokenId(), snapshot, fundingSource,
                request.getTieredRequestInput(), estimatedOutcome == null ? null : estimatedOutcome.getMatchedTier());
    }

    /** 按固定价格和任务倍率执行全额预扣。 */
    @Transactional
    public BillingSession reserveTask(TaskBillingReserveRequest request) {
        validateTaskReserveRequest(request);
        BillingRatioSnapshot ratioSnapshot = billingRatioService.resolve(request.getModelName(), request.getGroup());
        if (!ratioSnapshot.isUsePrice() || ratioSnapshot.isUseTieredExpression()) {
            throw new BusinessException(ErrorCode.NOT_IMPLEMENTED, "Task billing requires a fixed model price");
        }
        int baseQuota = billingQuotaCalculator.calculateFeeQuota(
                ratioSnapshot.getModelPrice(), ratioSnapshot.getGroupRatio(), ratioSnapshot.getQuotaPerUnit());
        int reservedQuota = applyTaskRatios(baseQuota, request.getOtherRatios());
        BillingReserveRequest fundingRequest = new BillingReserveRequest(
                request.getRequestId(), request.getUserId(), request.getTokenId(), request.getModelName(),
                request.getGroup(), request.getChannelType(), 0, 0);
        BillingFundingReservation fundingReservation = billingFundingSelector.reserveWithTrust(
                fundingRequest, reservedQuota, ratioSnapshot.getQuotaPerUnit(), true);
        FundingSource fundingSource = fundingReservation.getFundingSource();
        int frozenReservedQuota = fundingSource.preConsumedAmount();
        BillingSnapshot snapshot = new BillingSnapshot(
                request.getModelName().trim(), request.getGroup().trim(), request.getChannelType(), 0, 0,
                ratioSnapshot.getModelRatio(), ratioSnapshot.getGroupRatio(), ratioSnapshot.getCompletionRatio(),
                ratioSnapshot.getCacheRatio(), ratioSnapshot.getCacheCreationRatio(), ratioSnapshot.getCacheCreation5mRatio(),
                ratioSnapshot.getCacheCreation1hRatio(), ratioSnapshot.getImageRatio(),
                ratioSnapshot.getInputAudioPricePerMillionTokens(), ratioSnapshot.getAudioRatio(),
                ratioSnapshot.getAudioCompletionRatio(), ratioSnapshot.isAudioRatioConfigured(),
                ratioSnapshot.isAudioCompletionRatioConfigured(), ratioSnapshot.isUsePrice(), ratioSnapshot.getModelPrice(),
                ratioSnapshot.isUseTieredExpression(), ratioSnapshot.getTieredExpression(), 0,
                ratioSnapshot.getQuotaPerUnit(), frozenReservedQuota, fundingReservation.isTrustQuotaBypassed());
        return new BillingSession(request.getUserId(), request.getTokenId(), snapshot, fundingSource);
    }

    @Transactional
    public void settle(BillingSession billingSession, int actualQuota) {
        validateSession(billingSession);
        if (billingSession.isSettled()) {
            return;
        }
        if (billingSession.isRefunded()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Billing session is already refunded");
        }
        int safeActualQuota = billingQuotaCalculator.checkedAdd(actualQuota, 0);
        int reservedQuota = billingSession.getSnapshot().getReservedQuota();
        settleFundingSource(billingSession, safeActualQuota - reservedQuota);
        billingSession.markSettled(safeActualQuota);
        billingQuotaWarningService.notifyIfQuotaIsLow(billingSession);
    }

    @Transactional
    public void refund(BillingSession billingSession) {
        validateSession(billingSession);
        if (billingSession.isRefunded()) {
            return;
        }
        if (billingSession.isSettled()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Billing session is already settled");
        }
        refundFundingSource(billingSession);
        billingSession.markRefunded();
    }

    @Transactional
    public void charge(Integer userId, Integer tokenId, int quota) {
        billingQuotaCalculator.checkedAdd(quota, 0);
        walletFundingService.reserve(userId, tokenId, quota);
    }

    private void validateReserveRequest(BillingReserveRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Billing reserve request is required");
        }
        if (request.getUserId() == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Billing user id is required");
        }
        if (request.getModelName() == null || request.getModelName().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Billing model name is required");
        }
        if (request.getGroup() == null || request.getGroup().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Billing group is required");
        }
    }

    private void validateFixedPriceMultiplier(BigDecimal fixedPriceMultiplier) {
        if (fixedPriceMultiplier == null || fixedPriceMultiplier.signum() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Fixed price multiplier must be positive");
        }
    }

    private void validateTaskReserveRequest(TaskBillingReserveRequest request) {
        if (request == null || request.getRequestId() == null || request.getRequestId().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task billing request id is required");
        }
        if (request.getUserId() == null || request.getModelName() == null || request.getModelName().isBlank()
                || request.getGroup() == null || request.getGroup().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task billing request is incomplete");
        }
    }

    private int applyTaskRatios(int baseQuota, Map<String, Double> otherRatios) {
        BigDecimal quota = BigDecimal.valueOf(baseQuota);
        if (otherRatios == null || otherRatios.isEmpty()) {
            return baseQuota;
        }
        for (Map.Entry<String, Double> entry : otherRatios.entrySet()) {
            Double ratio = entry.getValue();
            if (entry.getKey() == null || entry.getKey().isBlank() || ratio == null || !Double.isFinite(ratio) || ratio <= 0D) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task billing ratio is invalid");
            }
            quota = quota.multiply(BigDecimal.valueOf(ratio));
        }
        return billingQuotaCalculator.quotaFromDecimal(quota);
    }

    private void validateSession(BillingSession billingSession) {
        if (billingSession == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Billing session is required");
        }
    }

    private void settleFundingSource(BillingSession billingSession, int delta) {
        FundingSource fundingSource = billingSession.getFundingSource();
        if (fundingSource != null) {
            fundingSource.settle(delta);
            adjustSubscriptionTokenQuotaAfterSettlement(billingSession, fundingSource, delta);
            return;
        }
        if (delta > 0) {
            walletFundingService.reserve(billingSession.getUserId(), billingSession.getTokenId(), delta);
        } else if (delta < 0) {
            walletFundingService.refund(billingSession.getUserId(), billingSession.getTokenId(), -delta);
        }
    }

    private void refundFundingSource(BillingSession billingSession) {
        FundingSource fundingSource = billingSession.getFundingSource();
        if (fundingSource != null) {
            fundingSource.refund();
            refundSubscriptionTokenQuota(billingSession, fundingSource);
            return;
        }
        walletFundingService.refund(
                billingSession.getUserId(),
                billingSession.getTokenId(),
                billingSession.getSnapshot().getReservedQuota()
        );
    }

    private void adjustSubscriptionTokenQuotaAfterSettlement(BillingSession billingSession,
                                                              FundingSource fundingSource,
                                                              int delta) {
        if (!isSubscriptionFundingSource(fundingSource) || delta == 0) {
            return;
        }
        if (!tokenQuotaService.adjustAfterFundingSettled(billingSession.getTokenId(), delta)) {
            log.warn("Token quota adjustment skipped after subscription settlement, userId={}, tokenId={}, delta={}",
                    billingSession.getUserId(), billingSession.getTokenId(), delta);
        }
    }

    private void refundSubscriptionTokenQuota(BillingSession billingSession, FundingSource fundingSource) {
        if (!isSubscriptionFundingSource(fundingSource)) {
            return;
        }
        int reservedQuota = billingSession.getSnapshot().getReservedQuota();
        if (!tokenQuotaService.refund(billingSession.getTokenId(), reservedQuota)) {
            log.warn("Token quota refund skipped after subscription refund, userId={}, tokenId={}, quota={}",
                    billingSession.getUserId(), billingSession.getTokenId(), reservedQuota);
        }
    }

    private boolean isSubscriptionFundingSource(FundingSource fundingSource) {
        return fundingSource != null && SubscriptionFundingSource.SOURCE.equals(fundingSource.source());
    }

    private TieredExpressionOutcome calculateTieredEstimate(BillingRatioSnapshot ratioSnapshot,
                                                            BillingReserveRequest request) {
        TieredTokenUsage usage = new TieredTokenUsage(
                request.getPromptTokens(), request.getMaxTokens(), 0, 0, 0, 0, 0, 0, 0, 0, false);
        return tieredExpressionEvaluator.calculateQuotaValue(
                ratioSnapshot.getTieredExpression(),
                tieredExpressionEvaluator.buildTokenVariables(ratioSnapshot.getTieredExpression(), usage),
                ratioSnapshot.getGroupRatio(),
                ratioSnapshot.getQuotaPerUnit(),
                request.getTieredRequestInput()
        );
    }
}
