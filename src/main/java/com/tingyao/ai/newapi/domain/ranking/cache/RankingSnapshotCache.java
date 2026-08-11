package com.tingyao.ai.newapi.domain.ranking.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.tingyao.ai.newapi.web.dto.ranking.RankingsView;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** 管理排行榜五分钟进程内快照缓存。 */
@Component
public class RankingSnapshotCache {

    private final Cache<String, RankingsView> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(5))
            .maximumSize(4)
            .build();

    public RankingsView get(String period) {
        return cache.getIfPresent(period);
    }

    public void put(String period, RankingsView rankingsView) {
        cache.put(period, rankingsView);
    }

    public void invalidateAll() {
        cache.invalidateAll();
    }
}
