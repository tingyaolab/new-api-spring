package com.tingyao.ai.newapi.domain.billing.accounting;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.funding.FundingSource;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.QuotaClamp;
import com.tingyao.ai.newapi.domain.billing.model.TieredRequestInput;

public class BillingSession {

    private final Integer userId;
    private final Integer tokenId;
    private final BillingSnapshot snapshot;
    private final FundingSource fundingSource;
    private boolean settled;
    private boolean refunded;
    private int actualQuota;
    private QuotaClamp quotaClamp;
    private final TieredRequestInput tieredRequestInput;
    private final String estimatedTier;
    private String matchedTier;

    public BillingSession(Integer userId, Integer tokenId, BillingSnapshot snapshot) {
        this(userId, tokenId, snapshot, null);
    }

    public BillingSession(Integer userId, Integer tokenId, BillingSnapshot snapshot, FundingSource fundingSource) {
        this(userId, tokenId, snapshot, fundingSource, TieredRequestInput.empty(), null);
    }

    public BillingSession(Integer userId,
                          Integer tokenId,
                          BillingSnapshot snapshot,
                          FundingSource fundingSource,
                          TieredRequestInput tieredRequestInput,
                          String estimatedTier) {
        this.userId = userId;
        this.tokenId = tokenId;
        this.snapshot = snapshot;
        this.fundingSource = fundingSource;
        this.tieredRequestInput = tieredRequestInput == null ? TieredRequestInput.empty() : tieredRequestInput;
        this.estimatedTier = estimatedTier;
    }

    public Integer getUserId() {
        return userId;
    }

    public Integer getTokenId() {
        return tokenId;
    }

    public BillingSnapshot getSnapshot() {
        return snapshot;
    }

    public FundingSource getFundingSource() {
        return fundingSource;
    }

    public boolean isSettled() {
        return settled;
    }

    public boolean isRefunded() {
        return refunded;
    }

    public int getActualQuota() {
        return actualQuota;
    }

    public QuotaClamp getQuotaClamp() {
        return quotaClamp;
    }

    public TieredRequestInput getTieredRequestInput() {
        return tieredRequestInput;
    }

    public String getEstimatedTier() {
        return estimatedTier;
    }

    public String getMatchedTier() {
        return matchedTier;
    }

    public void noteMatchedTier(String matchedTier) {
        this.matchedTier = matchedTier;
    }

    /** 仅保留本次账单首次饱和，和 Go RelayInfo 的审计语义一致。 */
    public void noteQuotaClamp(QuotaClamp clamp) {
        if (quotaClamp == null && clamp != null) {
            quotaClamp = clamp;
        }
    }

    public void markSettled(int actualQuota) {
        ensureOpen();
        this.actualQuota = actualQuota;
        this.settled = true;
    }

    public void markRefunded() {
        ensureOpen();
        this.refunded = true;
    }

    private void ensureOpen() {
        if (settled) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Billing session is already settled");
        }
        if (refunded) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Billing session is already refunded");
        }
    }
}
