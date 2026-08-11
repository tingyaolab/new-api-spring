package com.tingyao.ai.newapi.domain.relay.google.tts.service;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.channel.google.realtime.tts.config.GoogleStreamingTtsChannelConfig;
import com.tingyao.ai.newapi.domain.channel.google.realtime.tts.config.GoogleStreamingTtsChannelConfigResolver;
import com.tingyao.ai.newapi.domain.relay.google.tts.transport.GoogleStreamingTtsClient;
import com.tingyao.ai.newapi.domain.relay.google.tts.transport.GoogleStreamingTtsSession;
import com.tingyao.ai.newapi.domain.relay.realtime.RealtimeRouteContextFactory;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingCoordinator;
import com.tingyao.ai.newapi.domain.relay.realtime.billing.RealtimeBillingSession;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsRelaySession;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import org.springframework.stereotype.Service;

/** 编排 Google TTS 的选路、建连、账务与首包失败重试。 */
@Service
public class GoogleStreamingTtsSessionOrchestrator {

    private final RealtimeRouteContextFactory routeContextFactory;
    private final GoogleStreamingTtsChannelConfigResolver channelConfigResolver;
    private final GoogleStreamingTtsClient ttsClient;
    private final RealtimeBillingCoordinator billingCoordinator;
    private final RetryDecisionService retryDecisionService;
    private final ChannelDisableTrigger channelDisableTrigger;

    public GoogleStreamingTtsSessionOrchestrator(RealtimeRouteContextFactory routeContextFactory,
                                                  GoogleStreamingTtsChannelConfigResolver channelConfigResolver,
                                                  GoogleStreamingTtsClient ttsClient,
                                                  RealtimeBillingCoordinator billingCoordinator,
                                                  RetryDecisionService retryDecisionService,
                                                  ChannelDisableTrigger channelDisableTrigger) {
        this.routeContextFactory = routeContextFactory;
        this.channelConfigResolver = channelConfigResolver;
        this.ttsClient = ttsClient;
        this.billingCoordinator = billingCoordinator;
        this.retryDecisionService = retryDecisionService;
        this.channelDisableTrigger = channelDisableTrigger;
    }

    public RealtimeTtsRelaySession open(TokenContext tokenContext, RealtimeRouteRequest routeRequest, String sessionId,
                                        RealtimeTtsAudioListener downstreamListener) {
        if (routeRequest == null || downstreamListener == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS request is invalid");
        }
        int retryIndex = routeRequest.getRetryIndex();
        RuntimeException lastFailure = null;
        while (retryIndex <= retryDecisionService.getMaxRetryTimes()) {
            RealtimeRouteContext routeContext = routeContextFactory.build(tokenContext, withRetryIndex(routeRequest, retryIndex));
            try {
                return open(routeContext, sessionId + "-" + retryIndex, downstreamListener);
            } catch (RuntimeException exception) {
                lastFailure = exception;
                boolean specifiedChannel = routeRequest.getRequestedChannelId() != null
                        || tokenContext.getSpecificChannelId() != null;
                if (!retryDecisionService.shouldRetry(null, exception, specifiedChannel, retryIndex)) {
                    throw exception;
                }
                retryIndex++;
            }
        }
        throw lastFailure == null
                ? new BusinessException(ErrorCode.BAD_GATEWAY, "Google streaming TTS retry attempts exhausted")
                : lastFailure;
    }

    /** 已选定渠道只建立会话，避免外层路由后再次随机选择。 */
    public RealtimeTtsRelaySession open(RealtimeRouteContext routeContext, String sessionId,
                                        RealtimeTtsAudioListener downstreamListener) {
        GoogleStreamingTtsChannelConfig config = channelConfigResolver.resolve(routeContext.getSelectedChannel());
        RealtimeBillingSession billingSession = billingCoordinator.openSession(sessionId, routeContext);
        GoogleStreamingTtsRelaySession relaySession = new GoogleStreamingTtsRelaySession(routeContext, billingSession,
                downstreamListener, channelDisableTrigger);
        try {
            GoogleStreamingTtsSession upstreamSession = ttsClient.openSession(config.getGrpcCallConfig(), relaySession);
            relaySession.attachUpstreamSession(upstreamSession);
            upstreamSession.start(config.getStartRequest());
            return relaySession;
        } catch (RuntimeException exception) {
            relaySession.close();
            if (isUpstreamFailure(exception)) {
                channelDisableTrigger.triggerAsync(routeContext.getSelectedChannel(), false, null, exception);
            }
            throw exception;
        }
    }

    private RealtimeRouteRequest withRetryIndex(RealtimeRouteRequest request, int retryIndex) {
        return new RealtimeRouteRequest(request.getModel(), request.getRequestPath(), request.getRequestBody(),
                request.getRequestHeaders(), retryIndex, request.getRequestedChannelId());
    }

    private boolean isUpstreamFailure(RuntimeException exception) {
        return !(exception instanceof BusinessException businessException)
                || ErrorCode.BAD_GATEWAY.equals(businessException.getErrorCode());
    }
}
