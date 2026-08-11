package com.tingyao.ai.newapi.domain.relay.realtime.billing;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayBillingService;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import java.util.LinkedHashMap;
import java.util.Map;

/** 管理单个实时会话内各音频分段的账务生命周期。 */
public class RealtimeBillingSession {

    private final String sessionId;
    private final RealtimeRouteContext routeContext;
    private final AudioRelayBillingService audioRelayBillingService;
    private final RealtimeAudioTokenEstimator realtimeAudioTokenEstimator;
    private final Map<Long, RealtimeBillingSegment> segments = new LinkedHashMap<>();
    private long nextSequence = 1;
    private boolean closed;

    public RealtimeBillingSession(String sessionId, RealtimeRouteContext routeContext,
                                  AudioRelayBillingService audioRelayBillingService,
                                  RealtimeAudioTokenEstimator realtimeAudioTokenEstimator) {
        this.sessionId = sessionId;
        this.routeContext = routeContext;
        this.audioRelayBillingService = audioRelayBillingService;
        this.realtimeAudioTokenEstimator = realtimeAudioTokenEstimator;
    }

    public synchronized RealtimeBillingSegment reserveInputAudio(int audioBytes, int sampleRateHertz,
                                                                 int channelCount) {
        ensureOpen();
        int inputAudioTokens = realtimeAudioTokenEstimator.estimateInputAudioTokens(audioBytes, sampleRateHertz,
                channelCount);
        long sequence = nextSequence++;
        BillingSession billingSession = audioRelayBillingService.reserve(buildSegmentRequestId(sequence),
                routeContext.getTokenContext(), routeContext.getRequestModel(), routeContext.getEffectiveGroup(),
                routeContext.getSelectedChannel().getType());
        RealtimeBillingSegment segment = new RealtimeBillingSegment(sequence, billingSession, inputAudioTokens);
        segments.put(sequence, segment);
        return segment;
    }

    /** 输出 PCM 分块在交付下游前预扣，按实际字节时长结算。 */
    public synchronized RealtimeBillingSegment reserveOutputAudio(int audioBytes, int sampleRateHertz,
                                                                   int channelCount) {
        ensureOpen();
        int outputAudioTokens = realtimeAudioTokenEstimator.estimateInputAudioTokens(audioBytes, sampleRateHertz,
                channelCount);
        return reserveOutputAudioTokens(outputAudioTokens);
    }

    /** 厂商协议提供独立音频 token 语义时，按其规则预扣输出分块。 */
    public synchronized RealtimeBillingSegment reserveOutputAudioTokens(int outputAudioTokens) {
        ensureOpen();
        if (outputAudioTokens <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime output audio tokens are invalid");
        }
        long sequence = nextSequence++;
        BillingSession billingSession = audioRelayBillingService.reserve(buildSegmentRequestId(sequence),
                routeContext.getTokenContext(), routeContext.getRequestModel(), routeContext.getEffectiveGroup(),
                routeContext.getSelectedChannel().getType());
        RealtimeBillingSegment segment = new RealtimeBillingSegment(sequence, billingSession, 0, outputAudioTokens);
        segments.put(sequence, segment);
        return segment;
    }

    /** gRPC 音频写入成功后立即结算，避免关闭会话时重复结算。 */
    public synchronized int settleSentInputAudio(long sequence) {
        RealtimeBillingSegment segment = requirePendingSegment(sequence);
        int quota = audioRelayBillingService.settleRealtime(segment.getBillingSession(), new AudioRelayUsageSnapshot(
                0, 0, segment.getInputAudioTokens(), 0, segment.getInputAudioTokens()));
        segment.markSettled();
        return quota;
    }

    /** 输出音频已交付给下游后结算，失败则由调用方显式退款。 */
    public synchronized int settleDeliveredOutputAudio(long sequence) {
        RealtimeBillingSegment segment = requirePendingSegment(sequence);
        return settleDeliveredOutputAudio(sequence, segment.getOutputAudioTokens());
    }

    /** 终态 usage 可用时，按实际输出音频 token 结算已交付的预扣分段。 */
    public synchronized int settleDeliveredOutputAudio(long sequence, int outputAudioTokens) {
        RealtimeBillingSegment segment = requirePendingSegment(sequence);
        if (outputAudioTokens < 0 || outputAudioTokens > segment.getOutputAudioTokens()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime output audio settlement is invalid");
        }
        int quota = audioRelayBillingService.settleRealtime(segment.getBillingSession(), new AudioRelayUsageSnapshot(
                0, 0, 0, outputAudioTokens, outputAudioTokens));
        segment.markSettled();
        return quota;
    }

    /** 音频尚未写入上游时显式退款。 */
    public synchronized void refundUnsentInputAudio(long sequence) {
        RealtimeBillingSegment segment = requirePendingSegment(sequence);
        audioRelayBillingService.refund(segment.getBillingSession());
        segment.markRefunded();
    }

    public synchronized void refundUndeliveredOutputAudio(long sequence) {
        RealtimeBillingSegment segment = requirePendingSegment(sequence);
        audioRelayBillingService.refund(segment.getBillingSession());
        segment.markRefunded();
    }

    /** 会话关闭时只退款尚未写入上游的预扣分段。 */
    public synchronized int closeAndRefundPending() {
        if (closed) {
            return 0;
        }
        closed = true;
        int refundedCount = 0;
        for (RealtimeBillingSegment segment : segments.values()) {
            if (segment.isSettled() || segment.isRefunded()) {
                continue;
            }
            audioRelayBillingService.refund(segment.getBillingSession());
            segment.markRefunded();
            refundedCount++;
        }
        return refundedCount;
    }

    private RealtimeBillingSegment requirePendingSegment(long sequence) {
        ensureOpen();
        RealtimeBillingSegment segment = segments.get(sequence);
        if (segment == null || segment.isSettled() || segment.isRefunded()) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Realtime billing segment is not pending");
        }
        return segment;
    }

    private String buildSegmentRequestId(long sequence) {
        return sessionId + "-audio-" + sequence;
    }

    private void ensureOpen() {
        if (closed) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Realtime billing session is closed");
        }
    }
}
