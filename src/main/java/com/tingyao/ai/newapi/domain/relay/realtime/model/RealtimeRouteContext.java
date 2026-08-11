package com.tingyao.ai.newapi.domain.relay.realtime.model;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;

/** 实时会话建立后不可变的渠道路由结果。 */
public class RealtimeRouteContext {

    private final TokenContext tokenContext;
    private final String effectiveGroup;
    private final String requestModel;
    private final String upstreamModel;
    private final int retryIndex;
    private final AbilityEntity selectedAbility;
    private final ChannelEntity selectedChannel;
    private final ChannelAffinityPreselectResult affinityPreselect;

    public RealtimeRouteContext(TokenContext tokenContext, String effectiveGroup, String requestModel,
                                String upstreamModel, int retryIndex, AbilityEntity selectedAbility,
                                ChannelEntity selectedChannel, ChannelAffinityPreselectResult affinityPreselect) {
        this.tokenContext = tokenContext;
        this.effectiveGroup = effectiveGroup;
        this.requestModel = requestModel;
        this.upstreamModel = upstreamModel;
        this.retryIndex = retryIndex;
        this.selectedAbility = selectedAbility;
        this.selectedChannel = selectedChannel;
        this.affinityPreselect = affinityPreselect;
    }

    public TokenContext getTokenContext() {
        return tokenContext;
    }

    public String getEffectiveGroup() {
        return effectiveGroup;
    }

    public String getRequestModel() {
        return requestModel;
    }

    public String getUpstreamModel() {
        return upstreamModel;
    }

    public int getRetryIndex() {
        return retryIndex;
    }

    public AbilityEntity getSelectedAbility() {
        return selectedAbility;
    }

    public ChannelEntity getSelectedChannel() {
        return selectedChannel;
    }

    public ChannelAffinityPreselectResult getAffinityPreselect() {
        return affinityPreselect;
    }

}
