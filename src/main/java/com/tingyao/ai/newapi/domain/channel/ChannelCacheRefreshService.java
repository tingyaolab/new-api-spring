package com.tingyao.ai.newapi.domain.channel;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ChannelCacheRefreshService {

    private static final Logger log = LoggerFactory.getLogger(ChannelCacheRefreshService.class);

    private final ChannelCache channelCache;
    private final AbilityRepository abilityRepository;
    private final ChannelRepository channelRepository;

    public ChannelCacheRefreshService(ChannelCache channelCache,
                                      AbilityRepository abilityRepository,
                                      ChannelRepository channelRepository) {
        this.channelCache = channelCache;
        this.abilityRepository = abilityRepository;
        this.channelRepository = channelRepository;
    }

    public ChannelCacheSnapshot refresh() {
        if (!abilityRepository.isPersistenceAvailable() || !channelRepository.isPersistenceAvailable()) {
            channelCache.replace(ChannelCacheSnapshot.empty());
            log.info("Channel cache refresh skipped, persistence is not available");
            return channelCache.snapshot();
        }

        List<AbilityEntity> abilities = abilityRepository.listEnabled();
        Set<Integer> channelIds = abilities.stream()
                .map(AbilityEntity::getChannelId)
                .collect(Collectors.toSet());
        Map<Integer, ChannelEntity> channelsById = channelRepository.mapEnabledChannelsByIds(channelIds);
        Map<ChannelCacheKey, List<ChannelRuntimeSnapshot>> candidates = buildCandidates(abilities, channelsById);
        ChannelCacheSnapshot nextSnapshot = new ChannelCacheSnapshot(candidates, channelsById.size(), abilities.size());
        channelCache.replace(nextSnapshot);
        log.info(
                "Channel cache refreshed, channelCount={}, abilityCount={}, routeCount={}",
                nextSnapshot.getChannelCount(),
                nextSnapshot.getAbilityCount(),
                nextSnapshot.getRouteCount()
        );
        return nextSnapshot;
    }

    private Map<ChannelCacheKey, List<ChannelRuntimeSnapshot>> buildCandidates(List<AbilityEntity> abilities,
                                                                               Map<Integer, ChannelEntity> channelsById) {
        Map<ChannelCacheKey, List<ChannelRuntimeSnapshot>> candidates = new LinkedHashMap<>();
        for (AbilityEntity ability : abilities) {
            ChannelEntity channel = channelsById.get(ability.getChannelId());
            if (channel == null) {
                continue;
            }
            ChannelCacheKey key = new ChannelCacheKey(ability.getAbilityGroup(), ability.getModel());
            candidates.computeIfAbsent(key, ignored -> new ArrayList<>()).add(toRuntimeSnapshot(ability, channel));
        }
        Map<ChannelCacheKey, List<ChannelRuntimeSnapshot>> sortedCandidates = new LinkedHashMap<>();
        for (Map.Entry<ChannelCacheKey, List<ChannelRuntimeSnapshot>> entry : candidates.entrySet()) {
            sortedCandidates.put(entry.getKey(), sortCandidates(entry.getValue()));
        }
        return Map.copyOf(sortedCandidates);
    }

    private List<ChannelRuntimeSnapshot> sortCandidates(Collection<ChannelRuntimeSnapshot> snapshots) {
        return snapshots.stream()
                .sorted((left, right) -> {
                    int priorityCompare = Long.compare(defaultLong(right.getPriority()), defaultLong(left.getPriority()));
                    if (priorityCompare != 0) {
                        return priorityCompare;
                    }
                    return Integer.compare(defaultInt(right.getWeight()), defaultInt(left.getWeight()));
                })
                .toList();
    }

    private ChannelRuntimeSnapshot toRuntimeSnapshot(AbilityEntity ability, ChannelEntity channel) {
        return new ChannelRuntimeSnapshot(
                channel.getId(),
                channel.getType(),
                channel.getName(),
                channel.getBaseUrl(),
                ability.getModel(),
                ability.getAbilityGroup(),
                ability.getPriority(),
                ability.getWeight(),
                channel.getModelMapping(),
                channel.getStatusCodeMapping(),
                channel.getParamOverride(),
                channel.getHeaderOverride(),
                channel.getSettings()
        );
    }

    private long defaultLong(Long value) {
        return value == null ? 0L : value;
    }

    private int defaultInt(Integer value) {
        return value == null ? 0 : value;
    }
}
