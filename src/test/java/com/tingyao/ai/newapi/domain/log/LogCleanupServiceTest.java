package com.tingyao.ai.newapi.domain.log;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LogCleanupServiceTest {

    private final LogRepository logRepository = mock(LogRepository.class);
    private final LogCleanupService logCleanupService = new LogCleanupService(logRepository);

    @Test
    void deleteHistoryLogsRejectsMissingTimestamp() {
        assertThatThrownBy(() -> logCleanupService.deleteHistoryLogs(0L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("target timestamp is required");
    }

    @Test
    void deleteHistoryLogsDeletesUntilLastPartialBatch() {
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        // Go legacy endpoint uses fixed batch size 100.
        when(logRepository.deleteBatchBefore(1000L, 100)).thenReturn(100, 100, 7);

        long deletedCount = logCleanupService.deleteHistoryLogs(1000L);

        assertThat(deletedCount).isEqualTo(207L);
        verify(logRepository, org.mockito.Mockito.times(3)).deleteBatchBefore(1000L, 100);
    }

    @Test
    void deleteHistoryLogsStopsWhenFirstBatchIsEmpty() {
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        // Zero rows still calls one batch.
        when(logRepository.deleteBatchBefore(1000L, 100)).thenReturn(0);

        long deletedCount = logCleanupService.deleteHistoryLogs(1000L);

        assertThat(deletedCount).isZero();
        verify(logRepository).deleteBatchBefore(1000L, 100);
    }
}
