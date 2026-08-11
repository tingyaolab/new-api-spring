package com.tingyao.ai.newapi.domain.channel;

import java.util.List;
import java.util.Map;

public class ChannelCacheSnapshot {

    private final Map<ChannelCacheKey, List<ChannelRuntimeSnapshot>> channelsByGroupAndModel;
    private final int channelCount;
    private final int abilityCount;

    public ChannelCacheSnapshot(Map<ChannelCacheKey, List<ChannelRuntimeSnapshot>> channelsByGroupAndModel,
                                int channelCount,
                                int abilityCount) {
        this.channelsByGroupAndModel = Map.copyOf(channelsByGroupAndModel);
        this.channelCount = channelCount;
        this.abilityCount = abilityCount;
    }

    public static ChannelCacheSnapshot empty() {
        return new ChannelCacheSnapshot(Map.of(), 0, 0);
    }

    public List<ChannelRuntimeSnapshot> getCandidates(String group, String model) {
        if (group == null || group.isBlank() || model == null || model.isBlank()) {
            return List.of();
        }
        return channelsByGroupAndModel.getOrDefault(new ChannelCacheKey(group, model), List.of());
    }

    public int getChannelCount() {
        return channelCount;
    }

    public int getAbilityCount() {
        return abilityCount;
    }

    public int getRouteCount() {
        return channelsByGroupAndModel.size();
    }
}
