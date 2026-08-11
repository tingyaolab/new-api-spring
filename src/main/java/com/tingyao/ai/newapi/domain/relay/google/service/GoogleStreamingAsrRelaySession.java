package com.tingyao.ai.newapi.domain.relay.google.service;

import com.google.cloud.speech.v2.StreamingRecognizeResponse;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.relay.google.transport.GoogleStreamingAsrListener;
import com.tingyao.ai.newapi.domain.relay.google.transport.GoogleStreamingAsrSession;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeAsrRelaySession;

/** Google STT 会话句柄，统一管理音频写入、分段账务和取消。 */
public class GoogleStreamingAsrRelaySession implements GoogleStreamingAsrListener, RealtimeAsrRelaySession {

    private final RealtimeRouteContext routeContext;
    private final RealtimeBillingSession billingSession;
    private final RealtimeAsrEventListener downstreamListener;
    private final ChannelDisableTrigger channelDisableTrigger;
    private final GoogleStreamingAsrResponseMapper responseMapper;
    private GoogleStreamingAsrSession upstreamSession;
    private boolean audioAttempted;
    private boolean responseReceived;
    private boolean closed;

    public GoogleStreamingAsrRelaySession(RealtimeRouteContext routeContext, RealtimeBillingSession billingSession,
                                          RealtimeAsrEventListener downstreamListener,
                                          ChannelDisableTrigger channelDisableTrigger,
                                          GoogleStreamingAsrResponseMapper responseMapper) {
        this.routeContext = routeContext;
        this.billingSession = billingSession;
        this.downstreamListener = downstreamListener;
        this.channelDisableTrigger = channelDisableTrigger;
        this.responseMapper = responseMapper;
    }

    public synchronized void attachUpstreamSession(GoogleStreamingAsrSession upstreamSession) {
        if (upstreamSession == null || this.upstreamSession != null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming ASR upstream session is invalid");
        }
        this.upstreamSession = upstreamSession;
    }

    /** 发送成功后结算本段；一旦尝试发送音频，不允许透明切换渠道。 */
    public synchronized int appendAudio(byte[] audioBytes, int sampleRateHertz, int channelCount) {
        ensureActive();
        if (audioBytes == null || audioBytes.length == 0) {
            return 0;
        }
        audioAttempted = true;
        long sequence = billingSession.reserveInputAudio(audioBytes.length, sampleRateHertz, channelCount).getSequence();
        try {
            upstreamSession.appendAudio(audioBytes);
            return billingSession.settleSentInputAudio(sequence);
        } catch (RuntimeException exception) {
            billingSession.refundUnsentInputAudio(sequence);
            triggerChannelDisable(exception);
            throw exception;
        }
    }

    public synchronized void endInput() {
        ensureActive();
        upstreamSession.endInput();
    }

    public synchronized boolean canRetryBeforeMedia() {
        return !closed && !audioAttempted && !responseReceived;
    }

    @Override
    public synchronized void onResponse(StreamingRecognizeResponse response) {
        for (RealtimeAsrEvent event : responseMapper.map(response)) {
            responseReceived = true;
            downstreamListener.onEvent(event);
        }
    }

    @Override
    public synchronized void onError(Throwable throwable) {
        if (closed) {
            return;
        }
        triggerChannelDisable(asRuntimeException(throwable));
        downstreamListener.onError(throwable);
    }

    @Override
    public synchronized void onCompleted() {
        if (closed) {
            return;
        }
        downstreamListener.onCompleted();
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
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming ASR relay session is closed");
        }
    }

    private void triggerChannelDisable(RuntimeException exception) {
        channelDisableTrigger.triggerAsync(routeContext.getSelectedChannel(), false, null, exception);
    }

    private RuntimeException asRuntimeException(Throwable throwable) {
        if (throwable instanceof RuntimeException runtimeException) {
            return runtimeException;
        }
        return new BusinessException(ErrorCode.BAD_GATEWAY,
                "Google streaming ASR upstream failed: " + throwable.getClass().getSimpleName());
    }
}
