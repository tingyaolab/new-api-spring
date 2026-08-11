package com.tingyao.ai.newapi.domain.relay.google.service;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.channel.google.realtime.config.GoogleStreamingAsrChannelConfig;
import com.tingyao.ai.newapi.domain.channel.google.realtime.config.GoogleStreamingAsrChannelConfigResolver;
import com.tingyao.ai.newapi.domain.relay.google.transport.GoogleStreamingAsrClient;
import com.tingyao.ai.newapi.domain.relay.google.transport.GoogleStreamingAsrSession;
import com.tingyao.ai.newapi.domain.relay.realtime.RealtimeRouteContextFactory;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingCoordinator;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeAsrRelaySession;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import org.springframework.stereotype.Service;

/** 编排 Google STT 的选路、建连、账务与同步首包失败重试。 */
@Service
public class GoogleStreamingAsrSessionOrchestrator {

    private final RealtimeRouteContextFactory realtimeRouteContextFactory;
    private final GoogleStreamingAsrChannelConfigResolver channelConfigResolver;
    private final GoogleStreamingAsrClient googleStreamingAsrClient;
    private final RealtimeBillingCoordinator realtimeBillingCoordinator;
    private final RetryDecisionService retryDecisionService;
    private final ChannelDisableTrigger channelDisableTrigger;
    private final GoogleStreamingAsrResponseMapper responseMapper;

    public GoogleStreamingAsrSessionOrchestrator(RealtimeRouteContextFactory realtimeRouteContextFactory,
                                                  GoogleStreamingAsrChannelConfigResolver channelConfigResolver,
                                                  GoogleStreamingAsrClient googleStreamingAsrClient,
                                                  RealtimeBillingCoordinator realtimeBillingCoordinator,
                                                  RetryDecisionService retryDecisionService,
                                                  ChannelDisableTrigger channelDisableTrigger,
                                                  GoogleStreamingAsrResponseMapper responseMapper) {
        this.realtimeRouteContextFactory = realtimeRouteContextFactory;
        this.channelConfigResolver = channelConfigResolver;
        this.googleStreamingAsrClient = googleStreamingAsrClient;
        this.realtimeBillingCoordinator = realtimeBillingCoordinator;
        this.retryDecisionService = retryDecisionService;
        this.channelDisableTrigger = channelDisableTrigger;
        this.responseMapper = responseMapper;
    }

    public GoogleStreamingAsrRelaySession open(TokenContext tokenContext, RealtimeRouteRequest routeRequest,
                                               String sessionId, int sampleRateHertz, boolean interimResults,
                                               RealtimeAsrEventListener downstreamListener) {
        if (downstreamListener == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming ASR listener is required");
        }
        int retryIndex = 0;
        RuntimeException lastFailure = null;
        while (true) {
            RealtimeRouteContext routeContext = realtimeRouteContextFactory.build(tokenContext,
                    withRetryIndex(routeRequest, retryIndex));
            GoogleStreamingAsrRelaySession relaySession = null;
            try {
                GoogleStreamingAsrChannelConfig config = channelConfigResolver.resolve(
                        routeContext.getSelectedChannel(), sampleRateHertz, interimResults);
                RealtimeBillingSession billingSession = realtimeBillingCoordinator.openSession(
                        sessionId + "-" + retryIndex, routeContext);
                relaySession = new GoogleStreamingAsrRelaySession(routeContext,
                        billingSession, downstreamListener, channelDisableTrigger, responseMapper);
                GoogleStreamingAsrSession upstreamSession = googleStreamingAsrClient.openSession(
                        config.getGrpcCallConfig(), relaySession);
                relaySession.attachUpstreamSession(upstreamSession);
                upstreamSession.start(config.getStartRequest());
                return relaySession;
            } catch (RuntimeException exception) {
                lastFailure = exception;
                if (relaySession != null) {
                    relaySession.close();
                }
                if (isUpstreamFailure(exception)) {
                    triggerChannelDisable(routeContext, exception);
                }
                if (!retryDecisionService.shouldRetry(null, exception,
                        routeRequest.getRequestedChannelId() != null || tokenContext.getSpecificChannelId() != null,
                        retryIndex)) {
                    throw exception;
                }
                retryIndex++;
            }
            if (retryIndex > retryDecisionService.getMaxRetryTimes()) {
                break;
            }
        }
        throw lastFailure == null
                ? new BusinessException(ErrorCode.BAD_GATEWAY, "Google streaming ASR retry attempts exhausted")
                : lastFailure;
    }

    /** 使用已选定渠道建立首个会话，避免上层按渠道分派后再次选路。 */
    public RealtimeAsrRelaySession open(RealtimeRouteContext routeContext, String sessionId, int sampleRateHertz,
                                        boolean interimResults, RealtimeAsrEventListener downstreamListener) {
        GoogleStreamingAsrChannelConfig config = channelConfigResolver.resolve(
                routeContext.getSelectedChannel(), sampleRateHertz, interimResults);
        RealtimeBillingSession billingSession = realtimeBillingCoordinator.openSession(sessionId, routeContext);
        GoogleStreamingAsrRelaySession relaySession = new GoogleStreamingAsrRelaySession(routeContext, billingSession,
                downstreamListener, channelDisableTrigger, responseMapper);
        try {
            GoogleStreamingAsrSession upstreamSession = googleStreamingAsrClient.openSession(
                    config.getGrpcCallConfig(), relaySession);
            relaySession.attachUpstreamSession(upstreamSession);
            upstreamSession.start(config.getStartRequest());
            return relaySession;
        } catch (RuntimeException exception) {
            relaySession.close();
            if (isUpstreamFailure(exception)) triggerChannelDisable(routeContext, exception);
            throw exception;
        }
    }

    private RealtimeRouteRequest withRetryIndex(RealtimeRouteRequest routeRequest, int retryIndex) {
        if (routeRequest == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime route request is required");
        }
        return new RealtimeRouteRequest(routeRequest.getModel(), routeRequest.getRequestPath(), routeRequest.getRequestBody(),
                routeRequest.getRequestHeaders(), retryIndex, routeRequest.getRequestedChannelId());
    }

    private void triggerChannelDisable(RealtimeRouteContext routeContext, RuntimeException exception) {
        channelDisableTrigger.triggerAsync(routeContext.getSelectedChannel(), false, null, exception);
    }

    private boolean isUpstreamFailure(RuntimeException exception) {
        return !(exception instanceof BusinessException businessException)
                || ErrorCode.BAD_GATEWAY.equals(businessException.getErrorCode());
    }
}
