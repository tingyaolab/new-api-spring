package com.tingyao.ai.newapi.domain.relay.route;

import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

class ChannelSelectionPolicyTest {

    @Test
    void selectReturnsOnlyCandidateDirectly() {
        ChannelSelectionPolicy policy = new ChannelSelectionPolicy(bound -> 0);
        ChannelRuntimeSnapshot selectedChannel = policy.select(
                List.of(snapshot(1, 10, 0)),
                ChannelRouteRequest.firstAttempt("default", "gpt-4o")
        );

        assertThat(selectedChannel.getId()).isEqualTo(1);
    }

    @Test
    void selectUsesEqualWeightWhenAllWeightsAreZero() {
        ChannelSelectionPolicy policy = new ChannelSelectionPolicy(bound -> 100);
        ChannelRuntimeSnapshot selectedChannel = policy.select(
                List.of(
                        snapshot(1, 10, 0),
                        snapshot(2, 10, 0)
                ),
                ChannelRouteRequest.firstAttempt("default", "gpt-4o")
        );

        assertThat(selectedChannel.getId()).isEqualTo(2);
    }

    @Test
    void selectAmplifiesLowAverageWeights() {
        AtomicLong seenBound = new AtomicLong();
        ChannelSelectionPolicy policy = new ChannelSelectionPolicy(bound -> {
            seenBound.set(bound);
            return 100;
        });

        ChannelRuntimeSnapshot selectedChannel = policy.select(
                List.of(
                        snapshot(1, 10, 1),
                        snapshot(2, 10, 2)
                ),
                ChannelRouteRequest.firstAttempt("default", "gpt-4o")
        );

        assertThat(seenBound.get()).isEqualTo(300);
        assertThat(selectedChannel.getId()).isEqualTo(2);
    }

    @Test
    void selectUsesNormalWeightWhenAverageWeightIsHighEnough() {
        AtomicLong seenBound = new AtomicLong();
        ChannelSelectionPolicy policy = new ChannelSelectionPolicy(bound -> {
            seenBound.set(bound);
            return 19;
        });

        ChannelRuntimeSnapshot selectedChannel = policy.select(
                List.of(
                        snapshot(1, 10, 20),
                        snapshot(2, 10, 30)
                ),
                ChannelRouteRequest.firstAttempt("default", "gpt-4o")
        );

        assertThat(seenBound.get()).isEqualTo(50);
        assertThat(selectedChannel.getId()).isEqualTo(1);
    }

    @Test
    void selectUsesRetryIndexAsPriorityLayer() {
        ChannelSelectionPolicy policy = new ChannelSelectionPolicy(bound -> 0);
        ChannelRuntimeSnapshot selectedChannel = policy.select(
                List.of(
                        snapshot(1, 100, 1),
                        snapshot(2, 50, 1),
                        snapshot(3, 10, 1)
                ),
                new ChannelRouteRequest("default", "gpt-4o", 1, null, null)
        );

        assertThat(selectedChannel.getId()).isEqualTo(2);
    }

    @Test
    void selectClampsRetryIndexToLastPriorityLayer() {
        ChannelSelectionPolicy policy = new ChannelSelectionPolicy(bound -> 0);
        ChannelRuntimeSnapshot selectedChannel = policy.select(
                List.of(
                        snapshot(1, 100, 1),
                        snapshot(2, 50, 1)
                ),
                new ChannelRouteRequest("default", "gpt-4o", 5, null, null)
        );

        assertThat(selectedChannel.getId()).isEqualTo(2);
    }

    @Test
    void selectKeepsRequestedChannelWhenAvailable() {
        ChannelSelectionPolicy policy = new ChannelSelectionPolicy(bound -> 0);
        ChannelRuntimeSnapshot selectedChannel = policy.select(
                List.of(
                        snapshot(1, 100, 1),
                        snapshot(2, 50, 1)
                ),
                new ChannelRouteRequest("default", "gpt-4o", 0, 2, null)
        );

        assertThat(selectedChannel.getId()).isEqualTo(2);
    }

    private ChannelRuntimeSnapshot snapshot(Integer id, long priority, int weight) {
        return new ChannelRuntimeSnapshot(
                id,
                1,
                "channel-" + id,
                "https://example.com",
                "gpt-4o",
                "default",
                priority,
                weight,
                null,
                null,
                null,
                null,
                null
        );
    }
}
