package com.tingyao.ai.newapi.domain.quota;

import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class QuotaDataBufferTest {

    @Test
    void addMergesSameDashboardDimension() {
        QuotaDataBuffer buffer = new QuotaDataBuffer();

        buffer.add(quotaData(10, 20, 1));
        buffer.add(quotaData(15, 30, 1));

        List<QuotaDataEntity> snapshot = buffer.drain();
        assertThat(snapshot).hasSize(1);
        assertThat(snapshot.get(0).getTokenUsed()).isEqualTo(25);
        assertThat(snapshot.get(0).getQuota()).isEqualTo(50);
        assertThat(snapshot.get(0).getCount()).isEqualTo(2);
        assertThat(buffer.size()).isZero();
    }

    @Test
    void restoreMergesFailedEntryWithNewUsage() {
        QuotaDataBuffer buffer = new QuotaDataBuffer();
        QuotaDataEntity failedEntry = quotaData(10, 20, 1);

        buffer.add(quotaData(5, 7, 1));
        buffer.restore(List.of(failedEntry));

        QuotaDataEntity restored = buffer.drain().get(0);
        assertThat(restored.getTokenUsed()).isEqualTo(15);
        assertThat(restored.getQuota()).isEqualTo(27);
        assertThat(restored.getCount()).isEqualTo(2);
    }

    private QuotaDataEntity quotaData(int tokenUsed, int quota, int count) {
        QuotaDataEntity entity = new QuotaDataEntity();
        entity.setUserId(1);
        entity.setUsername("alice");
        entity.setModelName("gpt-4o");
        entity.setCreatedAt(3600L);
        entity.setUseGroup("default");
        entity.setTokenId(2);
        entity.setChannelId(3);
        entity.setNodeName("node-a");
        entity.setTokenUsed(tokenUsed);
        entity.setQuota(quota);
        entity.setCount(count);
        return entity;
    }
}
