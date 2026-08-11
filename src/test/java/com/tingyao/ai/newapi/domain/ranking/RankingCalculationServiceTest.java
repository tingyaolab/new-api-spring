package com.tingyao.ai.newapi.domain.ranking;

import com.tingyao.ai.newapi.domain.ranking.model.RankingModelMetadata;
import com.tingyao.ai.newapi.domain.ranking.model.RankingPeriod;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaBucketRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.RankingQuotaTotalRow;
import com.tingyao.ai.newapi.web.dto.ranking.RankingsView;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RankingCalculationServiceTest {

    private final RankingCalculationService rankingCalculationService = new RankingCalculationService();

    @Test
    void shouldBuildGoCompatibleLeaderboardAndHistory() {
        List<RankingQuotaTotalRow> current = List.of(total("model-a", 100), total("model-b", 50));
        List<RankingQuotaTotalRow> previous = List.of(total("model-b", 100), total("model-a", 50));
        List<RankingQuotaBucketRow> buckets = List.of(
                bucket("model-a", 1_728_000, 60),
                bucket("model-b", 1_728_000, 20),
                bucket("model-a", 1_814_400, 40),
                bucket("model-b", 1_814_400, 30)
        );
        Map<String, RankingModelMetadata> metadata = Map.of(
                "model-a", new RankingModelMetadata("Vendor A", "a.svg"),
                "model-b", new RankingModelMetadata("Vendor B", "b.svg")
        );

        RankingsView result = rankingCalculationService.build(
                current, buckets, previous, metadata, RankingPeriod.parse("week"));

        assertThat(result.getModels()).hasSize(2);
        assertThat(result.getModels().getFirst().getModelName()).isEqualTo("model-a");
        assertThat(result.getModels().getFirst().getShare()).isEqualTo(0.6667);
        assertThat(result.getModels().getFirst().getGrowthPct()).isEqualTo(100);
        assertThat(result.getTopMovers()).singleElement()
                .satisfies(mover -> assertThat(mover.getModelName()).isEqualTo("model-a"));
        assertThat(result.getTopDroppers()).singleElement()
                .satisfies(mover -> assertThat(mover.getModelName()).isEqualTo("model-b"));
        assertThat(result.getModelsHistory().getBuckets()).isEqualTo(2);
        assertThat(result.getModelsHistory().getPoints()).hasSize(4);
        assertThat(result.getVendorShareHistory().getPoints()).hasSize(4);
    }

    private RankingQuotaTotalRow total(String modelName, long tokens) {
        RankingQuotaTotalRow row = new RankingQuotaTotalRow();
        row.setModelName(modelName);
        row.setTotalTokens(tokens);
        return row;
    }

    private RankingQuotaBucketRow bucket(String modelName, long bucket, long tokens) {
        RankingQuotaBucketRow row = new RankingQuotaBucketRow();
        row.setModelName(modelName);
        row.setBucket(bucket);
        row.setTokens(tokens);
        return row;
    }
}
