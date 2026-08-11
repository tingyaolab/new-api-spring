package com.tingyao.ai.newapi.domain.relay.realtime.session;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.google.service.GoogleStreamingAsrSessionOrchestrator;
import com.tingyao.ai.newapi.domain.relay.qwen.service.QwenRealtimeAsrSessionOrchestrator;
import com.tingyao.ai.newapi.domain.relay.realtime.RealtimeRouteContextFactory;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import org.springframework.stereotype.Service;

/** 根据实际选中的渠道类型创建 Google 或 Qwen 实时 ASR 会话。 */
@Service
public class RealtimeAsrSessionRouter {

    private final RealtimeRouteContextFactory routeContextFactory;
    private final GoogleStreamingAsrSessionOrchestrator googleOrchestrator;
    private final QwenRealtimeAsrSessionOrchestrator qwenOrchestrator;
    private final RetryDecisionService retryDecisionService;

    public RealtimeAsrSessionRouter(RealtimeRouteContextFactory routeContextFactory,
                                    GoogleStreamingAsrSessionOrchestrator googleOrchestrator,
                                    QwenRealtimeAsrSessionOrchestrator qwenOrchestrator,
                                    RetryDecisionService retryDecisionService) {
        this.routeContextFactory = routeContextFactory;
        this.googleOrchestrator = googleOrchestrator;
        this.qwenOrchestrator = qwenOrchestrator;
        this.retryDecisionService = retryDecisionService;
    }

    public RealtimeAsrRelaySession open(TokenContext tokenContext, RealtimeRouteRequest routeRequest, String sessionId,
                                        String language, RealtimeAsrEventListener listener) {
        int retryIndex = routeRequest.getRetryIndex();
        RuntimeException lastFailure = null;
        AutoGroupRetryState autoGroupRetryState = new AutoGroupRetryState();
        while (retryDecisionService.canAttemptWithAutoGroup(tokenContext, retryIndex, autoGroupRetryState)) {
            RealtimeRouteContext routeContext = routeContextFactory.build(tokenContext,
                    withRetryIndex(routeRequest, retryIndex), autoGroupRetryState);
            try {
                return openSelected(routeContext, sessionId + "-" + retryIndex, language, listener);
            } catch (RuntimeException exception) {
                lastFailure = exception;
                boolean requestedChannel = routeRequest.getRequestedChannelId() != null
                        || tokenContext.getSpecificChannelId() != null;
                if (!retryDecisionService.shouldRetry(null, exception, requestedChannel, retryIndex,
                        retryDecisionService.allowsCrossGroupRetry(tokenContext))) {
                    throw exception;
                }
                retryDecisionService.advanceAutoGroupRetry(tokenContext, autoGroupRetryState);
                retryIndex++;
            }
        }
        throw lastFailure == null
                ? new BusinessException(ErrorCode.BAD_GATEWAY, "Realtime ASR retry attempts exhausted")
                : lastFailure;
    }

    private RealtimeAsrRelaySession openSelected(RealtimeRouteContext routeContext, String sessionId,
                                                 String language, RealtimeAsrEventListener listener) {
        Integer channelType = routeContext.getSelectedChannel().getType();
        if (Integer.valueOf(ChannelConstants.TYPE_ALI).equals(channelType)) {
            return qwenOrchestrator.open(routeContext, sessionId, language, listener);
        }
        return googleOrchestrator.open(routeContext, sessionId, 16_000, true, listener);
    }

    private RealtimeRouteRequest withRetryIndex(RealtimeRouteRequest request, int retryIndex) {
        return new RealtimeRouteRequest(request.getModel(), request.getRequestPath(), request.getRequestBody(),
                request.getRequestHeaders(), retryIndex, request.getRequestedChannelId());
    }
}
