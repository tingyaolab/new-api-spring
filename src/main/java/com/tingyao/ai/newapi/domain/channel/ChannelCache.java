package com.tingyao.ai.newapi.domain.channel;

import com.tingyao.ai.newapi.domain.model.matching.ModelNameMatchingNormalizer;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Component
public class ChannelCache {

    private final AtomicReference<ChannelCacheSnapshot> snapshot = new AtomicReference<>(ChannelCacheSnapshot.empty());
    private final ModelNameMatchingNormalizer modelNameMatchingNormalizer;

    public ChannelCache(ModelNameMatchingNormalizer modelNameMatchingNormalizer) {
        this.modelNameMatchingNormalizer = modelNameMatchingNormalizer;
    }

    public ChannelCacheSnapshot snapshot() {
        return snapshot.get();
    }

    public void replace(ChannelCacheSnapshot nextSnapshot) {
        if (nextSnapshot == null) {
            snapshot.set(ChannelCacheSnapshot.empty());
            return;
        }
        snapshot.set(nextSnapshot);
    }

    /** 精确候选为空时才使用规范化模型，防止通配能力覆盖专用能力。 */
    public List<ChannelRuntimeSnapshot> getCandidates(String group, String model) {
        ChannelCacheSnapshot currentSnapshot = snapshot.get();
        List<ChannelRuntimeSnapshot> candidates = currentSnapshot.getCandidates(group, model);
        if (!candidates.isEmpty()) {
            return candidates;
        }
        String matchingModel = modelNameMatchingNormalizer.normalize(model);
        if (matchingModel == null || matchingModel.equals(model)) {
            return List.of();
        }
        return currentSnapshot.getCandidates(group, matchingModel);
    }
}
