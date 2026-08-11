package com.tingyao.ai.newapi.domain.quota;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.repository.QuotaDataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuotaDataServiceTest {

    private final QuotaDataRepository quotaDataRepository = mock(QuotaDataRepository.class);
    private final OptionService optionService = mock(OptionService.class);
    private QuotaDataBuffer quotaDataBuffer;
    private QuotaDataService quotaDataService;

    @BeforeEach
    void setUp() {
        quotaDataBuffer = new QuotaDataBuffer();
        quotaDataService = new QuotaDataService(quotaDataRepository, quotaDataBuffer, optionService);
        when(quotaDataRepository.isPersistenceAvailable()).thenReturn(true);
        when(optionService.getValue("DataExportEnabled")).thenReturn(Optional.of("true"));
    }

    @Test
    void aggregateRoundsCreatedAtToHour() {
        QuotaDataAggregateRequest request = new QuotaDataAggregateRequest(
                1,
                "alice",
                "gpt-4o",
                10,
                100,
                null,
                "default",
                140,
                140,
                3661L
        );

        quotaDataService.aggregate(request);

        List<QuotaDataEntity> snapshot = quotaDataBuffer.drain();
        assertThat(snapshot).hasSize(1);
        QuotaDataEntity quotaDataEntity = snapshot.get(0);
        assertThat(quotaDataEntity.getUserId()).isEqualTo(1);
        assertThat(quotaDataEntity.getUsername()).isEqualTo("alice");
        assertThat(quotaDataEntity.getModelName()).isEqualTo("gpt-4o");
        assertThat(quotaDataEntity.getTokenId()).isEqualTo(10);
        assertThat(quotaDataEntity.getChannelId()).isEqualTo(100);
        assertThat(quotaDataEntity.getUseGroup()).isEqualTo("default");
        assertThat(quotaDataEntity.getTokenUsed()).isEqualTo(140);
        assertThat(quotaDataEntity.getCount()).isEqualTo(1);
        assertThat(quotaDataEntity.getQuota()).isEqualTo(140);
        assertThat(quotaDataEntity.getCreatedAt()).isEqualTo(3600L);
    }

    @Test
    void aggregateSkipsEmptyUsage() {
        QuotaDataAggregateRequest request = new QuotaDataAggregateRequest(
                1,
                "alice",
                "gpt-4o",
                10,
                100,
                null,
                "default",
                0,
                0,
                3661L
        );

        quotaDataService.aggregate(request);

        assertThat(quotaDataBuffer.size()).isZero();
    }

    @Test
    void aggregateRejectsNegativeUsage() {
        QuotaDataAggregateRequest request = new QuotaDataAggregateRequest(
                1,
                "alice",
                "gpt-4o",
                10,
                100,
                null,
                "default",
                -1,
                0,
                3661L
        );

        assertThatThrownBy(() -> quotaDataService.aggregate(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Quota data token used must not be negative");
    }
}
