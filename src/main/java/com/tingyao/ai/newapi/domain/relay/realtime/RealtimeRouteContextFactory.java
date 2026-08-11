package com.tingyao.ai.newapi.domain.relay.realtime;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRoutingService;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RelayRoutePreparation;
import com.tingyao.ai.newapi.domain.relay.route.RelayRoutingPreparationService;
import org.springframework.stereotype.Service;

/** 为实时语音会话构造独立路由上下文，不混入 Chat 请求语义。 */
@Service
public class RealtimeRouteContextFactory {

    private final ChannelRoutingService channelRoutingService;
    private final RelayRoutingPreparationService relayRoutingPreparationService;

    public RealtimeRouteContextFactory(ChannelRoutingService channelRoutingService,
                                       RelayRoutingPreparationService relayRoutingPreparationService) {
        this.channelRoutingService = channelRoutingService;
        this.relayRoutingPreparationService = relayRoutingPreparationService;
    }

    public RealtimeRouteContext build(TokenContext tokenContext, RealtimeRouteRequest routeRequest) {
        return build(tokenContext, routeRequest, null);
    }

    public RealtimeRouteContext build(TokenContext tokenContext,
                                      RealtimeRouteRequest routeRequest,
                                      AutoGroupRetryState autoGroupRetryState) {
        if (routeRequest == null || routeRequest.getModel() == null || routeRequest.getModel().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime route model is required");
        }
        String requestModel = routeRequest.getModel().trim();
        RelayRoutePreparation preparation = relayRoutingPreparationService.prepare(tokenContext, requestModel,
                routeRequest.getRequestPath(), routeRequest.getRequestBody(), routeRequest.getRequestHeaders(),
                routeRequest.getRetryIndex(), routeRequest.getRequestedChannelId());
        ChannelRuntimeSnapshot selectedRoute = channelRoutingService.selectRoute(tokenContext, new ChannelRouteRequest(
                preparation.getEffectiveGroup(), requestModel, routeRequest.getRetryIndex(),
                preparation.getRequestedChannelId(), null), autoGroupRetryState);
        String effectiveGroup = selectedRoute.getGroup();
        ChannelAffinityPreselectResult affinityPreselect = preparation.getAffinityPreselect()
                .withInitialSelectedChannelId(selectedRoute.getId());
        return new RealtimeRouteContext(tokenContext, effectiveGroup, requestModel,
                relayRoutingPreparationService.resolveUpstreamModel(selectedRoute, requestModel),
                routeRequest.getRetryIndex(), relayRoutingPreparationService.toAbilityEntity(selectedRoute),
                relayRoutingPreparationService.loadSelectedChannel(selectedRoute), affinityPreselect);
    }
}
