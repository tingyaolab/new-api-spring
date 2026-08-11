package com.tingyao.ai.newapi.domain.relay.realtime.openai.billing;

import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayBillingService;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.OpenAiRealtimeUsage;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;

/** 对单个 OpenAI Realtime 会话执行 response 级增量扣费和断连补扣。 */
public class OpenAiRealtimeBillingSession {

    private final String sessionId;
    private final String requestId;
    private final RealtimeRouteContext routeContext;
    private final AudioRelayBillingService audioRelayBillingService;
    private final OpenAiRealtimeUsageAccumulator usageAccumulator;
    private final OpenAiRealtimeLogRecordService logRecordService;
    private final RelayUsageAccountingService usageAccountingService;
    private final long startedAtMillis;
    private OpenAiRealtimeUsage totalUsage = OpenAiRealtimeUsage.empty();
    private int totalQuota;
    private long segmentSequence;
    private boolean closed;

    public OpenAiRealtimeBillingSession(String sessionId, String requestId, RealtimeRouteContext routeContext,
                                        AudioRelayBillingService audioRelayBillingService,
                                        OpenAiRealtimeUsageAccumulator usageAccumulator,
                                        OpenAiRealtimeLogRecordService logRecordService,
                                        RelayUsageAccountingService usageAccountingService) {
        this.sessionId = sessionId;
        this.requestId = requestId;
        this.routeContext = routeContext;
        this.audioRelayBillingService = audioRelayBillingService;
        this.usageAccumulator = usageAccumulator;
        this.logRecordService = logRecordService;
        this.usageAccountingService = usageAccountingService;
        this.startedAtMillis = System.currentTimeMillis();
    }

    public synchronized void recordClientEvent(String payload) {
        if (!closed) {
            usageAccumulator.recordClientEvent(payload);
        }
    }

    public synchronized void recordUpstreamEvent(String payload) {
        if (closed) {
            return;
        }
        OpenAiRealtimeUsage responseUsage = usageAccumulator.recordUpstreamEvent(payload);
        if (responseUsage != null && responseUsage.getTotalTokens() > 0) {
            // 上游 response.done usage 优先；缺失时 accumulator 已回退当前本地估算。
            charge(responseUsage);
        }
    }

    public synchronized void close(String closeReason) {
        if (closed) {
            return;
        }
        closed = true;
        OpenAiRealtimeUsage pendingUsage = usageAccumulator.drainPendingUsage();
        RuntimeException settlementFailure = null;
        try {
            // 覆盖连接在 response.done 之前断开的场景，避免已转发内容漏计费。
            if (pendingUsage.getTotalTokens() > 0) {
                charge(pendingUsage);
            }
        } catch (RuntimeException exception) {
            settlementFailure = exception;
        } finally {
            usageAccountingService.recordSettledUsage(routeContext, totalQuota);
            logRecordService.record(routeContext, requestId, totalUsage, totalQuota,
                    System.currentTimeMillis() - startedAtMillis, closeReason);
        }
        if (settlementFailure != null) {
            throw settlementFailure;
        }
    }

    private void charge(OpenAiRealtimeUsage usage) {
        BillingSession billingSession = audioRelayBillingService.reserve(
                sessionId + "-response-" + (++segmentSequence),
                routeContext.getTokenContext(), routeContext.getRequestModel(), routeContext.getEffectiveGroup(),
                routeContext.getSelectedChannel().getType());
        try {
            int quota = audioRelayBillingService.settleRealtime(billingSession, usage.toAudioRelayUsageSnapshot());
            totalUsage = totalUsage.add(usage);
            totalQuota = safeAdd(totalQuota, quota);
        } catch (RuntimeException exception) {
            if (!billingSession.isSettled() && !billingSession.isRefunded()) {
                audioRelayBillingService.refund(billingSession);
            }
            throw exception;
        }
    }

    private int safeAdd(int left, int right) {
        long value = (long) left + Math.max(0, right);
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }
}
