package com.tingyao.ai.newapi.domain.ranking;

import com.tingyao.ai.newapi.domain.ranking.cache.RankingSnapshotCache;
import com.tingyao.ai.newapi.domain.ranking.model.RankingModelMetadata;
import com.tingyao.ai.newapi.domain.ranking.model.RankingPeriod;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaTotalRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.repository.QuotaDataRepository;
import com.tingyao.ai.newapi.web.dto.ranking.RankingsView;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 编排排行榜查询、元数据加载与快照缓存。 */
@Service
public class RankingQueryService {

    private final QuotaDataRepository quotaDataRepository;
    private final RankingMetadataService rankingMetadataService;
    private final RankingCalculationService rankingCalculationService;
    private final RankingSnapshotCache rankingSnapshotCache;
    private final Clock clock;

    public RankingQueryService(QuotaDataRepository quotaDataRepository,
                               RankingMetadataService rankingMetadataService,
                               RankingCalculationService rankingCalculationService,
                               RankingSnapshotCache rankingSnapshotCache,
                               Clock clock) {
        this.quotaDataRepository = quotaDataRepository;
        this.rankingMetadataService = rankingMetadataService;
        this.rankingCalculationService = rankingCalculationService;
        this.rankingSnapshotCache = rankingSnapshotCache;
        this.clock = clock;
    }

    public RankingsView query(String requestedPeriod) {
        RankingPeriod period = RankingPeriod.parse(requestedPeriod);
        // 每个周期独立缓存，避免高频重复执行三次聚合查询。
        RankingsView cachedSnapshot = rankingSnapshotCache.get(period.getId());
        if (cachedSnapshot != null) {
            return cachedSnapshot;
        }

        Instant now = clock.instant();
        long currentEnd = now.getEpochSecond();
        long currentStart = now.minus(period.getDuration()).getEpochSecond();
        long previousEnd = currentStart - 1;
        long previousStart = Instant.ofEpochSecond(currentStart)
                .minus(period.getDuration())
                .getEpochSecond();

        // 当前分桶用于趋势，上期总量仅用于排名与增长率比较。
        List<RankingQuotaTotalRow> currentTotals = quotaDataRepository.listRankingQuotaTotals(
                currentStart, currentEnd);
        List<RankingQuotaBucketRow> currentBuckets = quotaDataRepository.listRankingQuotaBuckets(
                currentStart, currentEnd, period.getBucketSize());
        List<RankingQuotaTotalRow> previousTotals = quotaDataRepository.listRankingQuotaTotals(
                previousStart, previousEnd);
        Map<String, RankingModelMetadata> metadata = rankingMetadataService.resolveMetadata(
                collectModelNames(currentTotals, currentBuckets, previousTotals));

        RankingsView snapshot = rankingCalculationService.build(
                currentTotals, currentBuckets, previousTotals, metadata, period);
        rankingSnapshotCache.put(period.getId(), snapshot);
        return snapshot;
    }

    private Set<String> collectModelNames(List<RankingQuotaTotalRow> currentTotals,
                                          List<RankingQuotaBucketRow> currentBuckets,
                                          List<RankingQuotaTotalRow> previousTotals) {
        Set<String> modelNames = new LinkedHashSet<>();
        addTotalModelNames(modelNames, currentTotals);
        addTotalModelNames(modelNames, previousTotals);
        for (RankingQuotaBucketRow row : currentBuckets) {
            if (row.getModelName() != null && !row.getModelName().isBlank()) {
                modelNames.add(row.getModelName());
            }
        }
        return modelNames;
    }

    private void addTotalModelNames(Set<String> modelNames, List<RankingQuotaTotalRow> totals) {
        for (RankingQuotaTotalRow row : totals) {
            if (row.getModelName() != null && !row.getModelName().isBlank()) {
                modelNames.add(row.getModelName());
            }
        }
    }
}
