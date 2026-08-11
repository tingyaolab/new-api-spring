package com.tingyao.ai.newapi.domain.relay.realtime.billing;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayBillingService;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import org.springframework.stereotype.Service;

/** 创建实时会话的分段账务协调器。 */
@Service
public class RealtimeBillingCoordinator {

    private final AudioRelayBillingService audioRelayBillingService;
    private final RealtimeAudioTokenEstimator realtimeAudioTokenEstimator;

    public RealtimeBillingCoordinator(AudioRelayBillingService audioRelayBillingService,
                                      RealtimeAudioTokenEstimator realtimeAudioTokenEstimator) {
        this.audioRelayBillingService = audioRelayBillingService;
        this.realtimeAudioTokenEstimator = realtimeAudioTokenEstimator;
    }

    public RealtimeBillingSession openSession(String sessionId, RealtimeRouteContext routeContext) {
        if (sessionId == null || sessionId.isBlank() || routeContext == null || routeContext.getSelectedChannel() == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime billing session is invalid");
        }
        return new RealtimeBillingSession(sessionId.trim(), routeContext, audioRelayBillingService,
                realtimeAudioTokenEstimator);
    }
}
