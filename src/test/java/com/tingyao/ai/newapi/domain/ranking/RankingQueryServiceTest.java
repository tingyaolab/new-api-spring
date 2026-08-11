package com.tingyao.ai.newapi.domain.ranking;

import com.tingyao.ai.newapi.domain.ranking.cache.RankingSnapshotCache;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.repository.QuotaDataRepository;
import com.tingyao.ai.newapi.web.dto.ranking.ModelHistoryView;
import com.tingyao.ai.newapi.web.dto.ranking.RankingsView;
import com.tingyao.ai.newapi.web.dto.ranking.VendorShareHistoryView;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anySet;

class RankingQueryServiceTest {

    @Test
    void shouldReturnEmptySnapshotAndReuseWeekCacheWhenPersistenceIsUnavailable() {
        QuotaDataRepository repository = mock(QuotaDataRepository.class);
        RankingMetadataService metadataService = mock(RankingMetadataService.class);
        RankingCalculationService calculationService = mock(RankingCalculationService.class);
        RankingSnapshotCache cache = new RankingSnapshotCache();
        Clock clock = Clock.fixed(Instant.parse("2026-07-26T12:00:00Z"), ZoneOffset.UTC);
        RankingQueryService service = new RankingQueryService(
                repository, metadataService, calculationService, cache, clock);
        RankingsView emptySnapshot = emptySnapshot();

        when(repository.listRankingQuotaTotals(anyLong(), anyLong())).thenReturn(List.of());
        when(repository.listRankingQuotaBuckets(anyLong(), anyLong(), anyLong())).thenReturn(List.of());
        when(metadataService.resolveMetadata(anySet())).thenReturn(Map.of());
        when(calculationService.build(anyList(), anyList(), anyList(), anyMap(), any()))
                .thenReturn(emptySnapshot);

        RankingsView first = service.query("week");
        RankingsView second = service.query("week");

        assertThat(first).isSameAs(emptySnapshot);
        assertThat(second).isSameAs(emptySnapshot);
        verify(repository, times(2)).listRankingQuotaTotals(
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong());
    }

    private RankingsView emptySnapshot() {
        return new RankingsView(
                List.of(), List.of(), List.of(), List.of(),
                new ModelHistoryView(List.of(), List.of(), 0),
                new VendorShareHistoryView(List.of(), List.of(), 0)
        );
    }
}
