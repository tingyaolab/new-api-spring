package com.tingyao.ai.newapi.domain.relay.google.tts.service;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.relay.google.tts.transport.GoogleStreamingTtsListener;
import com.tingyao.ai.newapi.domain.relay.google.tts.transport.GoogleStreamingTtsSession;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSegment;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsRelaySession;

/** Google TTS 会话句柄，负责输出音频的分段结算和关闭退款。 */
public class GoogleStreamingTtsRelaySession implements GoogleStreamingTtsListener, RealtimeTtsRelaySession {

    private static final int PCM_SAMPLE_RATE_HERTZ = 24_000;
    private final RealtimeRouteContext routeContext;
    private final RealtimeBillingSession billingSession;
    private final RealtimeTtsAudioListener downstreamListener;
    private final ChannelDisableTrigger channelDisableTrigger;
    private GoogleStreamingTtsSession upstreamSession;
    private boolean outputReceived;
    private boolean closed;

    public GoogleStreamingTtsRelaySession(RealtimeRouteContext routeContext, RealtimeBillingSession billingSession,
                                          RealtimeTtsAudioListener downstreamListener,
                                          ChannelDisableTrigger channelDisableTrigger) {
        this.routeContext = routeContext;
        this.billingSession = billingSession;
        this.downstreamListener = downstreamListener;
        this.channelDisableTrigger = channelDisableTrigger;
    }

    public synchronized void attachUpstreamSession(GoogleStreamingTtsSession upstreamSession) {
        if (upstreamSession == null || this.upstreamSession != null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming TTS upstream session is invalid");
        }
        this.upstreamSession = upstreamSession;
    }

    @Override
    public synchronized void appendText(String text) {
        ensureActive();
        upstreamSession.appendText(text);
    }

    @Override
    public synchronized void endInput() {
        ensureActive();
        upstreamSession.endInput();
    }

    @Override
    public synchronized boolean canRetryBeforeOutput() {
        return !closed && !outputReceived;
    }

    @Override
    public synchronized void onAudioChunk(byte[] audioBytes) {
        if (closed || audioBytes == null || audioBytes.length == 0) {
            return;
        }
        outputReceived = true;
        RealtimeBillingSegment segment = billingSession.reserveOutputAudio(audioBytes.length, PCM_SAMPLE_RATE_HERTZ, 1);
        try {
            downstreamListener.onAudioChunk(audioBytes);
            billingSession.settleDeliveredOutputAudio(segment.getSequence());
        } catch (RuntimeException exception) {
            billingSession.refundUndeliveredOutputAudio(segment.getSequence());
            throw exception;
        }
    }

    @Override
    public synchronized void onError(Throwable throwable) {
        if (closed) {
            return;
        }
        channelDisableTrigger.triggerAsync(routeContext.getSelectedChannel(), false, null, asRuntimeException(throwable));
        downstreamListener.onError(throwable);
    }

    @Override
    public synchronized void onCompleted() {
        if (!closed) {
            downstreamListener.onCompleted();
        }
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            if (upstreamSession != null) {
                upstreamSession.close();
            }
        } finally {
            billingSession.closeAndRefundPending();
        }
    }

    private void ensureActive() {
        if (closed || upstreamSession == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming TTS relay session is closed");
        }
    }

    private RuntimeException asRuntimeException(Throwable throwable) {
        if (throwable instanceof RuntimeException runtimeException) {
            return runtimeException;
        }
        return new BusinessException(ErrorCode.BAD_GATEWAY,
                "Google streaming TTS upstream failed: " + throwable.getClass().getSimpleName());
    }
}
