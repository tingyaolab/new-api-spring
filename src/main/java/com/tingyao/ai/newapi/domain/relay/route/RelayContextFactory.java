package com.tingyao.ai.newapi.domain.relay.route;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.springframework.stereotype.Service;
@Service
public class RelayContextFactory {

    private final ChannelRoutingService channelRoutingService;
    private final ChannelDefaultBaseUrlResolver channelDefaultBaseUrlResolver;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;
    private final RelayRoutingPreparationService relayRoutingPreparationService;

    public RelayContextFactory(ChannelRoutingService channelRoutingService,
                               ChannelDefaultBaseUrlResolver channelDefaultBaseUrlResolver,
                               ChannelKeyRuntimeService channelKeyRuntimeService,
                               RelayRoutingPreparationService relayRoutingPreparationService) {
        this.channelRoutingService = channelRoutingService;
        this.channelDefaultBaseUrlResolver = channelDefaultBaseUrlResolver;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
        this.relayRoutingPreparationService = relayRoutingPreparationService;
    }

    public RelayContext build(TokenContext tokenContext, ValidatedRelayChatRequest validatedRequest) {
        return build(tokenContext, validatedRequest, 0, null);
    }

    public RelayContext build(TokenContext tokenContext,
                              ValidatedRelayChatRequest validatedRequest,
                              int retryIndex,
                              Integer requestedChannelId) {
        return build(tokenContext, validatedRequest, retryIndex, requestedChannelId, null);
    }

    public RelayContext build(TokenContext tokenContext,
                              ValidatedRelayChatRequest validatedRequest,
                              int retryIndex,
                              Integer requestedChannelId,
                              AutoGroupRetryState autoGroupRetryState) {
        String requestModel = validatedRequest.getRequest().getModel().trim();
        RelayRoutePreparation routePreparation = relayRoutingPreparationService.prepare(tokenContext, requestModel,
                validatedRequest.getRequestPath(), validatedRequest.getRootNode(), validatedRequest.getRequestHeaders(),
                retryIndex, requestedChannelId);
        String effectiveGroup = routePreparation.getEffectiveGroup();
        ChannelAffinityPreselectResult affinityPreselect = routePreparation.getAffinityPreselect();
        Integer resolvedRequestedChannelId = routePreparation.getRequestedChannelId();

        ChannelRouteRequest routeRequest = new ChannelRouteRequest(
                effectiveGroup, requestModel, retryIndex, resolvedRequestedChannelId, null);
        ChannelRuntimeSnapshot selectedRoute = channelRoutingService.selectRoute(
                tokenContext, routeRequest, autoGroupRetryState);
        effectiveGroup = selectedRoute.getGroup();
        return buildRelayContext(tokenContext, validatedRequest, requestModel, effectiveGroup, retryIndex,
                affinityPreselect, selectedRoute, routeRequest);
    }

    private RelayContext buildRelayContext(TokenContext tokenContext, ValidatedRelayChatRequest validatedRequest,
                                           String requestModel, String effectiveGroup, int retryIndex,
                                           ChannelAffinityPreselectResult affinityPreselect,
                                           ChannelRuntimeSnapshot selectedRoute, ChannelRouteRequest routeRequest) {
        ChannelEntity selectedChannel = relayRoutingPreparationService.loadSelectedChannel(selectedRoute);
        String upstreamModel = relayRoutingPreparationService.resolveUpstreamModel(selectedRoute, requestModel);
        normalizeChannelBaseUrl(selectedChannel);
        ChannelKeySelection keySelection = channelKeyRuntimeService.select(selectedChannel);
        ChannelAffinityPreselectResult enrichedAffinityPreselect = affinityPreselect
                .withInitialSelectedChannelId(selectedChannel.getId());

        return new RelayContext(
                tokenContext,
                validatedRequest,
                effectiveGroup,
                requestModel,
                upstreamModel,
                retryIndex,
                relayRoutingPreparationService.toAbilityEntity(selectedRoute),
                selectedChannel,
                enrichedAffinityPreselect,
                keySelection.getKey(),
                keySelection.getKeyIndex(),
                keySelection.isMultiKey()
        );
    }

    private void normalizeChannelBaseUrl(ChannelEntity selectedChannel) {
        if (selectedChannel.getBaseUrl() == null || selectedChannel.getBaseUrl().isBlank()) {
            // 空默认值必须保留给 Vertex 等专用 URL 构造器处理。
            selectedChannel.setBaseUrl(channelDefaultBaseUrlResolver.resolveDefault(selectedChannel.getType()));
        }
    }

}
