package com.tingyao.ai.newapi.domain.usage;

import com.tingyao.ai.newapi.domain.usage.model.UsageAccountingBatch;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UsageAccountingFlushServiceTest {

    @Test
    void flushRestoresOnlyFailedDimensions() {
        UsageAccountingBuffer buffer = new UsageAccountingBuffer();
        buffer.add(1, 10, 25);
        UsageAccountingWriteService writeService = mock(UsageAccountingWriteService.class);
        when(writeService.updateRequestCount(1, 1L)).thenReturn(true);
        when(writeService.updateChannelUsedQuota(10, 25L)).thenReturn(false);
        UsageAccountingFlushService flushService = new UsageAccountingFlushService(buffer, writeService);

        int flushedEntries = flushService.flush();

        assertThat(flushedEntries).isEqualTo(1);
        UsageAccountingBatch remaining = buffer.drain();
        assertThat(remaining.getUserRequestCounts()).isEmpty();
        assertThat(remaining.getChannelUsedQuotas()).containsEntry(10, 25L);
    }
}
