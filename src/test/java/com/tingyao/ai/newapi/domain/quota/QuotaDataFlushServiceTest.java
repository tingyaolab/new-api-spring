package com.tingyao.ai.newapi.domain.quota;

import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.repository.QuotaDataRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QuotaDataFlushServiceTest {

    @Test
    void flushPersistsAndRemovesBufferedEntry() {
        QuotaDataBuffer buffer = new QuotaDataBuffer();
        QuotaDataRepository repository = mock(QuotaDataRepository.class);
        QuotaDataEntity entity = quotaData();
        buffer.add(entity);
        when(repository.isPersistenceAvailable()).thenReturn(true);

        int flushedCount = new QuotaDataFlushService(buffer, repository).flush();

        assertThat(flushedCount).isEqualTo(1);
        assertThat(buffer.size()).isZero();
        verify(repository).aggregate(entity);
    }

    @Test
    void flushRestoresFailedEntry() {
        QuotaDataBuffer buffer = new QuotaDataBuffer();
        QuotaDataRepository repository = mock(QuotaDataRepository.class);
        QuotaDataEntity entity = quotaData();
        buffer.add(entity);
        when(repository.isPersistenceAvailable()).thenReturn(true);
        doThrow(new IllegalStateException("database unavailable")).when(repository).aggregate(entity);

        int flushedCount = new QuotaDataFlushService(buffer, repository).flush();

        assertThat(flushedCount).isZero();
        assertThat(buffer.size()).isEqualTo(1);
    }

    private QuotaDataEntity quotaData() {
        QuotaDataEntity entity = new QuotaDataEntity();
        entity.setUserId(1);
        entity.setUsername("alice");
        entity.setModelName("gpt-4o");
        entity.setCreatedAt(3600L);
        entity.setUseGroup("default");
        entity.setTokenId(2);
        entity.setChannelId(3);
        entity.setTokenUsed(10);
        entity.setQuota(20);
        entity.setCount(1);
        return entity;
    }
}
