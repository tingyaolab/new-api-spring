package com.tingyao.ai.newapi.domain.relay.route;

import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongUnaryOperator;

@Component
public class ChannelSelectionPolicy {

    private final LongUnaryOperator randomLong;

    public ChannelSelectionPolicy() {
        this(bound -> ThreadLocalRandom.current().nextLong(bound));
    }

    ChannelSelectionPolicy(LongUnaryOperator randomLong) {
        this.randomLong = randomLong;
    }

    public ChannelRuntimeSnapshot select(List<ChannelRuntimeSnapshot> candidates,
                                         ChannelRouteRequest routeRequest) {
        List<ChannelRuntimeSnapshot> filteredCandidates = filterCandidates(candidates, routeRequest);
        if (filteredCandidates.isEmpty()) {
            return null;
        }
        if (filteredCandidates.size() == 1) {
            return filteredCandidates.getFirst();
        }

        List<Long> priorities = collectSortedPriorities(filteredCandidates);
        int priorityIndex = Math.min(routeRequest.getRetryIndex(), priorities.size() - 1);
        long targetPriority = priorities.get(priorityIndex);
        List<ChannelRuntimeSnapshot> targetChannels = filterByPriority(filteredCandidates, targetPriority);
        return selectByWeight(targetChannels);
    }

    private List<ChannelRuntimeSnapshot> filterCandidates(List<ChannelRuntimeSnapshot> candidates,
                                                          ChannelRouteRequest routeRequest) {
        List<ChannelRuntimeSnapshot> filteredCandidates = new ArrayList<>();
        if (candidates == null || candidates.isEmpty()) {
            return filteredCandidates;
        }

        for (ChannelRuntimeSnapshot candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            if (routeRequest.getRequestedChannelId() != null
                    && !routeRequest.getRequestedChannelId().equals(candidate.getId())) {
                continue;
            }
            if (routeRequest.getChannelType() != null
                    && !routeRequest.getChannelType().equals(candidate.getType())) {
                continue;
            }
            filteredCandidates.add(candidate);
        }
        return filteredCandidates;
    }

    private List<Long> collectSortedPriorities(List<ChannelRuntimeSnapshot> candidates) {
        List<Long> priorities = new ArrayList<>();
        for (ChannelRuntimeSnapshot candidate : candidates) {
            long priority = defaultPriority(candidate.getPriority());
            if (!priorities.contains(priority)) {
                priorities.add(priority);
            }
        }
        priorities.sort(Comparator.reverseOrder());
        return priorities;
    }

    private List<ChannelRuntimeSnapshot> filterByPriority(List<ChannelRuntimeSnapshot> candidates, long targetPriority) {
        List<ChannelRuntimeSnapshot> targetChannels = new ArrayList<>();
        for (ChannelRuntimeSnapshot candidate : candidates) {
            if (defaultPriority(candidate.getPriority()) == targetPriority) {
                targetChannels.add(candidate);
            }
        }
        return targetChannels;
    }

    private ChannelRuntimeSnapshot selectByWeight(List<ChannelRuntimeSnapshot> targetChannels) {
        if (targetChannels.isEmpty()) {
            return null;
        }
        if (targetChannels.size() == 1) {
            return targetChannels.getFirst();
        }

        long sumWeight = sumWeights(targetChannels);
        int smoothingFactor = 1;
        int smoothingAdjustment = 0;
        if (sumWeight == 0) {
            sumWeight = targetChannels.size() * 100L;
            smoothingAdjustment = 100;
        } else if (sumWeight / targetChannels.size() < 10) {
            smoothingFactor = 100;
        }

        long totalWeight = sumWeight * smoothingFactor;
        long randomWeight = randomLong.applyAsLong(totalWeight);
        for (ChannelRuntimeSnapshot candidate : targetChannels) {
            randomWeight -= defaultWeight(candidate.getWeight()) * (long) smoothingFactor + smoothingAdjustment;
            if (randomWeight < 0) {
                return candidate;
            }
        }
        return targetChannels.getLast();
    }

    private long sumWeights(List<ChannelRuntimeSnapshot> targetChannels) {
        long sumWeight = 0;
        for (ChannelRuntimeSnapshot targetChannel : targetChannels) {
            sumWeight += defaultWeight(targetChannel.getWeight());
        }
        return sumWeight;
    }

    private long defaultPriority(Long priority) {
        return priority == null ? 0L : priority;
    }

    private int defaultWeight(Integer weight) {
        if (weight == null || weight < 0) {
            return 0;
        }
        return weight;
    }
}
