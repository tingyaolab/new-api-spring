package com.tingyao.ai.newapi.domain.relay.qwen.service;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.relay.qwen.transport.QwenRealtimeTtsSession;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeAudioTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSegment;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsRelaySession;
import java.util.ArrayList;
import java.util.List;

/** Qwen TTS 会话句柄，按 Qwen 官方输出音频 token 规则结算。 */
public class QwenRealtimeTtsRelaySession implements RealtimeTtsRelaySession, RealtimeTtsAudioListener {

    private static final int PCM_SAMPLE_RATE_HERTZ = 24_000;
    private final RealtimeRouteContext routeContext;
    private final RealtimeBillingSession billingSession;
    private final RealtimeAudioTokenEstimator tokenEstimator;
    private final RealtimeTtsAudioListener downstreamListener;
    private final ChannelDisableTrigger channelDisableTrigger;
    private QwenRealtimeTtsSession upstreamSession;
    private final List<RealtimeBillingSegment> deliveredOutputSegments = new ArrayList<>();
    private boolean outputReceived;
    private Integer reportedOutputAudioTokens;
    private boolean outputSettled;
    private boolean closed;

    public QwenRealtimeTtsRelaySession(RealtimeRouteContext routeContext, RealtimeBillingSession billingSession,
                                       RealtimeAudioTokenEstimator tokenEstimator,
                                       RealtimeTtsAudioListener downstreamListener,
                                       ChannelDisableTrigger channelDisableTrigger) {
        this.routeContext = routeContext;
        this.billingSession = billingSession;
        this.tokenEstimator = tokenEstimator;
        this.downstreamListener = downstreamListener;
        this.channelDisableTrigger = channelDisableTrigger;
    }

    public synchronized void attachUpstreamSession(QwenRealtimeTtsSession upstreamSession) {
        if (upstreamSession == null || this.upstreamSession != null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Qwen realtime TTS upstream session is invalid");
        }
        this.upstreamSession = upstreamSession;
    }

    @Override
    public synchronized void appendText(String text) { ensureActive(); upstreamSession.appendText(text); }

    @Override
    public synchronized void endInput() { ensureActive(); upstreamSession.endInput(); }

    @Override
    public synchronized boolean canRetryBeforeOutput() { return !closed && !outputReceived; }

    @Override
    public synchronized void onAudioChunk(byte[] audioBytes) {
        if (closed || audioBytes == null || audioBytes.length == 0) return;
        outputReceived = true;
        int outputTokens = tokenEstimator.estimateQwenTtsOutputAudioTokens(audioBytes.length,
                PCM_SAMPLE_RATE_HERTZ, 1);
        RealtimeBillingSegment segment = billingSession.reserveOutputAudioTokens(outputTokens);
        try {
            downstreamListener.onAudioChunk(audioBytes);
            deliveredOutputSegments.add(segment);
        } catch (RuntimeException exception) {
            billingSession.refundUndeliveredOutputAudio(segment.getSequence());
            throw exception;
        }
    }

    @Override
    public synchronized void onOutputAudioTokensReported(int outputAudioTokens) {
        if (!closed && outputAudioTokens >= 0) {
            reportedOutputAudioTokens = outputAudioTokens;
        }
    }

    @Override
    public synchronized void onError(Throwable throwable) {
        if (closed) return;
        channelDisableTrigger.triggerAsync(routeContext.getSelectedChannel(), false, null, asRuntimeException(throwable));
        downstreamListener.onError(throwable);
    }

    @Override
    public synchronized void onCompleted() {
        if (closed) return;
        settleDeliveredOutputAudio();
        downstreamListener.onCompleted();
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        try { if (upstreamSession != null) upstreamSession.close(); }
        finally { billingSession.closeAndRefundPending(); }
    }

    private void ensureActive() {
        if (closed || upstreamSession == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Qwen realtime TTS relay session is closed");
        }
    }

    private RuntimeException asRuntimeException(Throwable throwable) {
        if (throwable instanceof RuntimeException runtimeException) return runtimeException;
        return new BusinessException(ErrorCode.BAD_GATEWAY,
                "Qwen realtime TTS upstream failed: " + throwable.getClass().getSimpleName());
    }

    /** 将已交付分块按上游终态实际 usage 结算，usage 缺失时保留预估值。 */
    private void settleDeliveredOutputAudio() {
        if (outputSettled) return;
        int remainingTokens = reportedOutputAudioTokens == null ? -1 : reportedOutputAudioTokens;
        for (RealtimeBillingSegment segment : deliveredOutputSegments) {
            int settledTokens = remainingTokens < 0 ? segment.getOutputAudioTokens()
                    : Math.min(segment.getOutputAudioTokens(), remainingTokens);
            billingSession.settleDeliveredOutputAudio(segment.getSequence(), settledTokens);
            if (remainingTokens >= 0) remainingTokens -= settledTokens;
        }
        if (remainingTokens > 0) {
            RealtimeBillingSegment adjustment = billingSession.reserveOutputAudioTokens(remainingTokens);
            billingSession.settleDeliveredOutputAudio(adjustment.getSequence(), remainingTokens);
        }
        outputSettled = true;
    }
}
