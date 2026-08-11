package com.tingyao.ai.newapi.domain.relay.realtime.session;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.google.tts.service.GoogleStreamingTtsSessionOrchestrator;
import com.tingyao.ai.newapi.domain.relay.qwen.service.QwenRealtimeTtsSessionOrchestrator;
import com.tingyao.ai.newapi.domain.relay.realtime.RealtimeRouteContextFactory;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import org.springframework.stereotype.Service;

/** 根据实际选中的渠道类型创建 Google 或 Qwen 实时 TTS 会话。 */
@Service
public class RealtimeTtsSessionRouter {

    private final RealtimeRouteContextFactory routeContextFactory;
    private final GoogleStreamingTtsSessionOrchestrator googleOrchestrator;
    private final QwenRealtimeTtsSessionOrchestrator qwenOrchestrator;
    private final RetryDecisionService retryDecisionService;

    public RealtimeTtsSessionRouter(RealtimeRouteContextFactory routeContextFactory,
                                    GoogleStreamingTtsSessionOrchestrator googleOrchestrator,
                                    QwenRealtimeTtsSessionOrchestrator qwenOrchestrator,
                                    RetryDecisionService retryDecisionService) {
        this.routeContextFactory = routeContextFactory;
        this.googleOrchestrator = googleOrchestrator;
        this.qwenOrchestrator = qwenOrchestrator;
        this.retryDecisionService = retryDecisionService;
    }

    public RealtimeTtsRelaySession open(TokenContext tokenContext, RealtimeRouteRequest request, String sessionId,
                                        RealtimeTtsAudioListener listener) {
        int retryIndex = request.getRetryIndex();
        RuntimeException lastFailure = null;
        AutoGroupRetryState autoGroupRetryState = new AutoGroupRetryState();
        while (retryDecisionService.canAttemptWithAutoGroup(tokenContext, retryIndex, autoGroupRetryState)) {
            RealtimeRouteContext routeContext = routeContextFactory.build(
                    tokenContext, withRetryIndex(request, retryIndex), autoGroupRetryState);
            try {
                return openSelected(routeContext, sessionId + "-" + retryIndex, listener);
            } catch (RuntimeException exception) {
                lastFailure = exception;
                boolean specified = request.getRequestedChannelId() != null || tokenContext.getSpecificChannelId() != null;
                if (!retryDecisionService.shouldRetry(null, exception, specified, retryIndex,
                        retryDecisionService.allowsCrossGroupRetry(tokenContext))) {
                    throw exception;
                }
                retryDecisionService.advanceAutoGroupRetry(tokenContext, autoGroupRetryState);
                retryIndex++;
            }
        }
        throw lastFailure == null ? new BusinessException(ErrorCode.BAD_GATEWAY, "Realtime TTS retry attempts exhausted") : lastFailure;
    }

    private RealtimeTtsRelaySession openSelected(RealtimeRouteContext routeContext, String sessionId,
                                                 RealtimeTtsAudioListener listener) {
        if (Integer.valueOf(ChannelConstants.TYPE_ALI).equals(routeContext.getSelectedChannel().getType())) {
            return qwenOrchestrator.open(routeContext, sessionId, listener);
        }
        return googleOrchestrator.open(routeContext, sessionId, listener);
    }

    private RealtimeRouteRequest withRetryIndex(RealtimeRouteRequest request, int retryIndex) {
        return new RealtimeRouteRequest(request.getModel(), request.getRequestPath(), request.getRequestBody(),
                request.getRequestHeaders(), retryIndex, request.getRequestedChannelId());
    }
}
