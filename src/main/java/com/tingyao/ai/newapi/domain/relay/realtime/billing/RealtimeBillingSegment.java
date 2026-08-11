package com.tingyao.ai.newapi.domain.relay.realtime.billing;

import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;

/** 实时会话中单个音频分段的预扣与结算状态。 */
public class RealtimeBillingSegment {

    private final long sequence;
    private final BillingSession billingSession;
    private final int inputAudioTokens;
    private final int outputAudioTokens;
    private boolean settled;
    private boolean refunded;

    public RealtimeBillingSegment(long sequence, BillingSession billingSession, int inputAudioTokens) {
        this(sequence, billingSession, inputAudioTokens, 0);
    }

    public RealtimeBillingSegment(long sequence, BillingSession billingSession, int inputAudioTokens,
                                  int outputAudioTokens) {
        this.sequence = sequence;
        this.billingSession = billingSession;
        this.inputAudioTokens = inputAudioTokens;
        this.outputAudioTokens = outputAudioTokens;
    }

    public long getSequence() {
        return sequence;
    }

    public BillingSession getBillingSession() {
        return billingSession;
    }

    public int getInputAudioTokens() {
        return inputAudioTokens;
    }

    public int getOutputAudioTokens() {
        return outputAudioTokens;
    }

    public boolean isSettled() {
        return settled;
    }

    public boolean isRefunded() {
        return refunded;
    }

    public void markSettled() {
        this.settled = true;
    }

    public void markRefunded() {
        this.refunded = true;
    }
}
