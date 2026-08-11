package com.tingyao.ai.newapi.domain.billing.accounting;

import com.tingyao.ai.newapi.domain.billing.funding.FundingSource;
import com.tingyao.ai.newapi.domain.billing.funding.SubscriptionFundingSource;
import com.tingyao.ai.newapi.domain.subscription.SubscriptionPreConsumeResult;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class BillingLogMetadataAppender {

    private static final String SUBSCRIPTION_SOURCE = SubscriptionFundingSource.SOURCE;

    /** 将冻结的资金源信息写入消费日志，避免结算时重读用户偏好。 */
    public void append(Map<String, Object> other, BillingSession billingSession) {
        if (other == null || billingSession == null) {
            return;
        }
        appendQuotaSaturation(other, billingSession);
        appendTieredMetadata(other, billingSession);
        FundingSource fundingSource = billingSession.getFundingSource();
        if (fundingSource == null || fundingSource.source() == null || fundingSource.source().isBlank()) {
            return;
        }
        // 消费日志以冻结来源为准，便于后续核对实际扣费渠道。
        other.put("billing_source", fundingSource.source());
        if (!SUBSCRIPTION_SOURCE.equals(fundingSource.source())
                || !(fundingSource instanceof SubscriptionFundingSource subscriptionFundingSource)) {
            return;
        }
        SubscriptionPreConsumeResult result = subscriptionFundingSource.getPreConsumeResult();
        if (result == null) {
            return;
        }
        // 预扣结果属于本次账单会话，不应在记录日志时重新查询订阅。
        appendSubscriptionMetadata(other, billingSession, result);
    }

    private void appendTieredMetadata(Map<String, Object> other, BillingSession billingSession) {
        if (!billingSession.getSnapshot().isUseTieredExpression()) {
            return;
        }
        other.put("billing_mode", "tiered_expr");
        if (billingSession.getMatchedTier() != null && !billingSession.getMatchedTier().isBlank()) {
            other.put("matched_tier", billingSession.getMatchedTier());
        }
        if (billingSession.getEstimatedTier() != null && !billingSession.getEstimatedTier().isBlank()) {
            other.put("estimated_tier", billingSession.getEstimatedTier());
            other.put("crossed_tier", !billingSession.getEstimatedTier().equals(billingSession.getMatchedTier()));
        }
    }

    private void appendQuotaSaturation(Map<String, Object> other, BillingSession billingSession) {
        if (billingSession.getQuotaClamp() == null) {
            return;
        }
        Object existingAdminInfo = other.get("admin_info");
        Map<String, Object> adminInfo;
        if (existingAdminInfo instanceof Map<?, ?> existingMap) {
            adminInfo = new java.util.LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : existingMap.entrySet()) {
                if (entry.getKey() instanceof String key) {
                    adminInfo.put(key, entry.getValue());
                }
            }
        } else {
            adminInfo = new java.util.LinkedHashMap<>();
        }
        adminInfo.put("quota_saturation", billingSession.getQuotaClamp().toAuditMap());
        other.put("admin_info", adminInfo);
    }

    private void appendSubscriptionMetadata(Map<String, Object> other,
                                            BillingSession billingSession,
                                            SubscriptionPreConsumeResult result) {
        other.put("subscription_id", result.getUserSubscriptionId());
        other.put("subscription_pre_consumed", result.getPreConsumed());
        if (result.getPlanId() != null && result.getPlanId() > 0) {
            other.put("subscription_plan_id", result.getPlanId());
        }
        if (result.getPlanTitle() != null && !result.getPlanTitle().isBlank()) {
            other.put("subscription_plan_title", result.getPlanTitle());
        }

        long settlementDelta = resolveSettlementDelta(billingSession);
        if (settlementDelta != 0) {
            other.put("subscription_post_delta", settlementDelta);
        }
        long consumed = Math.max(result.getPreConsumed() + settlementDelta, 0L);
        if (consumed > 0) {
            other.put("subscription_consumed", consumed);
        }
        appendRemainingQuota(other, result, settlementDelta);
        other.put("wallet_quota_deducted", 0);
    }

    private long resolveSettlementDelta(BillingSession billingSession) {
        if (!billingSession.isSettled()) {
            return 0L;
        }
        // 实际额度与冻结额度的差额已由资金源结算处理。
        return (long) billingSession.getActualQuota() - billingSession.getSnapshot().getReservedQuota();
    }

    private void appendRemainingQuota(Map<String, Object> other,
                                      SubscriptionPreConsumeResult result,
                                      long settlementDelta) {
        long amountTotal = result.getAmountTotal();
        if (amountTotal <= 0) {
            return;
        }
        // 使用量基于预扣后的快照叠加结算差额。
        long amountUsed = Math.max(result.getAmountUsedAfter() + settlementDelta, 0L);
        other.put("subscription_total", amountTotal);
        other.put("subscription_used", amountUsed);
        other.put("subscription_remain", Math.max(amountTotal - amountUsed, 0L));
    }
}
