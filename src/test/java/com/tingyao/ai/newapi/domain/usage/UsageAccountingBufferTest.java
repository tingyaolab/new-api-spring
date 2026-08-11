package com.tingyao.ai.newapi.domain.usage;

import com.tingyao.ai.newapi.domain.usage.model.UsageAccountingBatch;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UsageAccountingBufferTest {

    @Test
    void aggregatesCountersByUserAndChannel() {
        UsageAccountingBuffer buffer = new UsageAccountingBuffer();

        buffer.add(1, 10, 30);
        buffer.add(1, 10, 20);
        buffer.add(2, 11, 0);

        UsageAccountingBatch batch = buffer.drain();
        assertThat(batch.getUserRequestCounts()).containsEntry(1, 2L).containsEntry(2, 1L);
        assertThat(batch.getChannelUsedQuotas()).containsEntry(10, 50L).doesNotContainKey(11);
        assertThat(buffer.drain().isEmpty()).isTrue();
    }

    @Test
    void restoreMergesWithNewlyRecordedUsage() {
        UsageAccountingBuffer buffer = new UsageAccountingBuffer();
        buffer.add(1, 10, 30);
        UsageAccountingBatch failedBatch = buffer.drain();
        buffer.add(1, 10, 20);

        buffer.restore(failedBatch);

        UsageAccountingBatch restored = buffer.drain();
        assertThat(restored.getUserRequestCounts()).containsEntry(1, 2L);
        assertThat(restored.getChannelUsedQuotas()).containsEntry(10, 50L);
    }
}
