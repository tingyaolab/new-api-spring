package com.tingyao.ai.newapi.domain.channel;

import com.tingyao.ai.newapi.domain.model.matching.ModelNameMatchingNormalizer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ChannelCacheTest {

    private final ChannelCache channelCache = new ChannelCache(new ModelNameMatchingNormalizer());

    @Test
    void prefersExactModelAndFallsBackToNormalizedModel() {
        ChannelRuntimeSnapshot exactRoute = route(1, "gemini-2.5-flash-thinking-1024");
        ChannelRuntimeSnapshot wildcardRoute = route(2, "gemini-2.5-flash-thinking-*");
        channelCache.replace(new ChannelCacheSnapshot(
                Map.of(
                        new ChannelCacheKey("default", exactRoute.getModel()), List.of(exactRoute),
                        new ChannelCacheKey("default", wildcardRoute.getModel()), List.of(wildcardRoute)
                ),
                2,
                2
        ));

        assertThat(channelCache.getCandidates("default", "gemini-2.5-flash-thinking-1024"))
                .containsExactly(exactRoute);
        assertThat(channelCache.getCandidates("default", "gemini-2.5-flash-thinking-2048"))
                .containsExactly(wildcardRoute);
    }

    private ChannelRuntimeSnapshot route(int id, String model) {
        return new ChannelRuntimeSnapshot(id, 1, "channel-" + id, "", model, "default",
                0L, 1, null, null, null, null, null);
    }
}
