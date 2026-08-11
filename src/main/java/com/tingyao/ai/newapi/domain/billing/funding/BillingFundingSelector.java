package com.tingyao.ai.newapi.domain.billing.funding;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.accounting.TokenQuotaService;
import com.tingyao.ai.newapi.domain.billing.accounting.WalletFundingService;
import com.tingyao.ai.newapi.domain.billing.model.BillingFundingReservation;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.trust.BillingTrustPolicy;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionFundingService;
import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class BillingFundingSelector {

    private static final Logger log = LoggerFactory.getLogger(BillingFundingSelector.class);

    private final BillingPreferenceService billingPreferenceService;
    private final WalletFundingService walletFundingService;
    private final SubscriptionFundingService subscriptionFundingService;
    private final TokenQuotaService tokenQuotaService;
    private final BillingTrustPolicy billingTrustPolicy;

    public BillingFundingSelector(BillingPreferenceService billingPreferenceService,
                                  WalletFundingService walletFundingService,
                                  SubscriptionFundingService subscriptionFundingService,
                                  TokenQuotaService tokenQuotaService,
                                  BillingTrustPolicy billingTrustPolicy) {
        this.billingPreferenceService = billingPreferenceService;
        this.walletFundingService = walletFundingService;
        this.subscriptionFundingService = subscriptionFundingService;
        this.tokenQuotaService = tokenQuotaService;
        this.billingTrustPolicy = billingTrustPolicy;
    }

    /** 保留既有调用入口，默认不允许 trust 旁路。 */
    public FundingSource reserve(BillingReserveRequest request, int reservedQuota) {
        return reserveWithTrust(request, reservedQuota, BigDecimal.ZERO, true).getFundingSource();
    }

    public BillingFundingReservation reserveWithTrust(BillingReserveRequest request,
                                                       int reservedQuota,
                                                       BigDecimal quotaPerUnit,
                                                       boolean forcePreConsume) {
        BillingFundingPreference preference = billingPreferenceService.resolvePreference(request.getUserId());

        // 资金源在预扣阶段确定，后续结算只能使用该冻结来源。
        return switch (preference) {
            case WALLET_ONLY -> reserveWallet(request, reservedQuota, quotaPerUnit, forcePreConsume);
            case SUBSCRIPTION_ONLY -> reserveSubscription(request, reservedQuota);
            case WALLET_FIRST -> reserveWalletFirst(request, reservedQuota, quotaPerUnit, forcePreConsume);
            case SUBSCRIPTION_FIRST -> reserveSubscriptionFirst(request, reservedQuota, quotaPerUnit, forcePreConsume);
        };
    }

    private BillingFundingReservation reserveSubscriptionFirst(BillingReserveRequest request,
                                                               int reservedQuota,
                                                               BigDecimal quotaPerUnit,
                                                               boolean forcePreConsume) {
        if (!subscriptionFundingService.hasActiveUserSubscription(request.getUserId())) {
            // 与 Go 保持一致：没有有效订阅时直接使用钱包。
            return reserveWallet(request, reservedQuota, quotaPerUnit, forcePreConsume);
        }
        try {
            return reserveSubscription(request, reservedQuota);
        } catch (BusinessException exception) {
            // 仅订阅额度耗尽允许回退，令牌额度不足必须直接返回。
            if (isSubscriptionQuotaInsufficient(exception)
                    && subscriptionFundingService.activeSubscriptionsAllowWalletOverflow(request.getUserId())) {
                return reserveWallet(request, reservedQuota, quotaPerUnit, forcePreConsume);
            }
            throw exception;
        }
    }

    private BillingFundingReservation reserveWalletFirst(BillingReserveRequest request,
                                                         int reservedQuota,
                                                         BigDecimal quotaPerUnit,
                                                         boolean forcePreConsume) {
        try {
            return reserveWallet(request, reservedQuota, quotaPerUnit, forcePreConsume);
        } catch (BusinessException exception) {
            // 避免将钱包以外的异常错误地转换为订阅扣费。
            if (isWalletQuotaInsufficient(exception)) {
                return reserveSubscription(request, reservedQuota);
            }
            throw exception;
        }
    }

    private BillingFundingReservation reserveWallet(BillingReserveRequest request,
                                                    int reservedQuota,
                                                    BigDecimal quotaPerUnit,
                                                    boolean forcePreConsume) {
        FundingSource fundingSource = new WalletFundingSource(walletFundingService, request.getUserId(), request.getTokenId());
        // Task 必须预扣，不能仅依赖策略实现来保证该约束。
        if (!forcePreConsume && billingTrustPolicy.shouldBypassWalletPreConsume(request, quotaPerUnit, false)) {
            return new BillingFundingReservation(fundingSource, true);
        }
        fundingSource.preConsume(reservedQuota);
        return new BillingFundingReservation(fundingSource, false);
    }

    private BillingFundingReservation reserveSubscription(BillingReserveRequest request, int reservedQuota) {
        String requestId = request.getRequestId();
        if (requestId == null || requestId.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Billing request id is required for subscription funding");
        }
        FundingSource fundingSource = new SubscriptionFundingSource(
                subscriptionFundingService,
                requestId,
                request.getUserId(),
                request.getModelName(),
                reservedQuota
        );
        // 订阅调用即使预估为零，也至少冻结一个令牌额度。
        int subscriptionReservedQuota = Math.max(reservedQuota, 1);
        // Go 先预扣令牌，资金源预扣失败时必须对称回滚。
        tokenQuotaService.reserve(request.getTokenId(), subscriptionReservedQuota);
        try {
            fundingSource.preConsume(reservedQuota);
            return new BillingFundingReservation(fundingSource, false);
        } catch (RuntimeException exception) {
            // 订阅预扣失败时先回滚 token，后续才能安全尝试钱包回退。
            if (!tokenQuotaService.refund(request.getTokenId(), subscriptionReservedQuota)) {
                log.warn("Token quota rollback skipped after subscription pre-consume failure, userId={}, tokenId={}, quota={}",
                        request.getUserId(), request.getTokenId(), subscriptionReservedQuota);
            }
            throw exception;
        }
    }

    private boolean isSubscriptionQuotaInsufficient(BusinessException exception) {
        String message = exception.getMessage();
        if (message == null) {
            return false;
        }
        String normalizedMessage = message.toLowerCase();
        return normalizedMessage.contains("subscription quota is insufficient")
                || normalizedMessage.contains("no active subscription");
    }

    private boolean isWalletQuotaInsufficient(BusinessException exception) {
        String message = exception.getMessage();
        return message != null && message.toLowerCase().contains("user quota is not enough");
    }
}
