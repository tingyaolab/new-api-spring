package com.tingyao.ai.newapi.domain.relay.qwen.service;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.relay.qwen.transport.QwenRealtimeAsrSession;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeAsrRelaySession;

/** 管理 Qwen-ASR 音频分段账务、事件转发与主动取消。 */
public class QwenRealtimeAsrRelaySession implements RealtimeAsrRelaySession, RealtimeAsrEventListener {

    private final RealtimeRouteContext routeContext;
    private final RealtimeBillingSession billingSession;
    private final RealtimeAsrEventListener downstreamListener;
    private final ChannelDisableTrigger channelDisableTrigger;
    private QwenRealtimeAsrSession upstreamSession;
    private boolean audioAttempted;
    private boolean responseReceived;
    private boolean closed;

    public QwenRealtimeAsrRelaySession(RealtimeRouteContext routeContext, RealtimeBillingSession billingSession,
                                       RealtimeAsrEventListener downstreamListener,
                                       ChannelDisableTrigger channelDisableTrigger) {
        this.routeContext = routeContext;
        this.billingSession = billingSession;
        this.downstreamListener = downstreamListener;
        this.channelDisableTrigger = channelDisableTrigger;
    }

    public synchronized void attachUpstreamSession(QwenRealtimeAsrSession upstreamSession) {
        if (upstreamSession == null || this.upstreamSession != null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Qwen realtime ASR upstream session is invalid");
        }
        this.upstreamSession = upstreamSession;
    }

    @Override
    public synchronized int appendAudio(byte[] audioBytes, int sampleRateHertz, int channelCount) {
        ensureActive();
        if (audioBytes == null || audioBytes.length == 0) return 0;
        audioAttempted = true;
        long sequence = billingSession.reserveInputAudio(audioBytes.length, sampleRateHertz, channelCount).getSequence();
        try {
            upstreamSession.appendAudio(audioBytes);
            return billingSession.settleSentInputAudio(sequence);
        } catch (RuntimeException exception) {
            billingSession.refundUnsentInputAudio(sequence);
            triggerDisable(exception);
            throw exception;
        }
    }

    @Override
    public synchronized void endInput() { ensureActive(); upstreamSession.endInput(); }

    @Override
    public synchronized boolean canRetryBeforeMedia() { return !closed && !audioAttempted && !responseReceived; }

    @Override
    public synchronized void onEvent(RealtimeAsrEvent event) {
        responseReceived = true;
        downstreamListener.onEvent(event);
    }

    @Override
    public synchronized void onError(Throwable throwable) {
        if (closed) return;
        triggerDisable(new BusinessException(ErrorCode.BAD_GATEWAY, "Qwen realtime ASR upstream failed"));
        downstreamListener.onError(throwable);
    }

    @Override
    public synchronized void onCompleted() { if (!closed) downstreamListener.onCompleted(); }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        try { if (upstreamSession != null) upstreamSession.close(); }
        finally { billingSession.closeAndRefundPending(); }
    }

    private void ensureActive() {
        if (closed || upstreamSession == null) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Qwen realtime ASR session is closed");
    }

    private void triggerDisable(RuntimeException exception) {
        channelDisableTrigger.triggerAsync(routeContext.getSelectedChannel(), false, null, exception);
    }
}
