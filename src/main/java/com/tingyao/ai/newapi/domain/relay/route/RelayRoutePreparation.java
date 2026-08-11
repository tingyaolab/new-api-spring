package com.tingyao.ai.newapi.domain.relay.route;

import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;

/** 协议无关的 Relay 选路预处理结果。 */
public class RelayRoutePreparation {

    private final String effectiveGroup;
    private final ChannelAffinityPreselectResult affinityPreselect;
    private final Integer requestedChannelId;

    public RelayRoutePreparation(String effectiveGroup, ChannelAffinityPreselectResult affinityPreselect,
                                 Integer requestedChannelId) {
        this.effectiveGroup = effectiveGroup;
        this.affinityPreselect = affinityPreselect;
        this.requestedChannelId = requestedChannelId;
    }

    public String getEffectiveGroup() {
        return effectiveGroup;
    }

    public ChannelAffinityPreselectResult getAffinityPreselect() {
        return affinityPreselect;
    }

    public Integer getRequestedChannelId() {
        return requestedChannelId;
    }
}
