package com.tingyao.ai.newapi.infrastructure.persistence.log.repository;

import com.tingyao.ai.newapi.domain.log.LogSearchCriteria;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse.ClickHouseLogStore;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.mapper.LogMapper;
import com.tingyao.ai.newapi.support.util.RequestIdGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LogRepositoryClickHouseTest {

    @Test
    void clickHouseQueryFillsChannelNameFromMainDatabase() {
        ObjectProvider<LogMapper> mapperProvider = mock(ObjectProvider.class);
        ClickHouseLogStore clickHouseLogStore = mock(ClickHouseLogStore.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        RequestIdGenerator requestIdGenerator = mock(RequestIdGenerator.class);
        LogRepository repository = new LogRepository(
                mapperProvider, clickHouseLogStore, channelRepository, requestIdGenerator
        );
        LogSearchCriteria criteria = new LogSearchCriteria();
        LogEntity logEntity = new LogEntity();
        logEntity.setChannelId(7);
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setId(7);
        channelEntity.setName("primary-channel");
        when(clickHouseLogStore.isEnabled()).thenReturn(true);
        when(clickHouseLogStore.searchLogs(criteria, 0, 20)).thenReturn(List.of(logEntity));
        when(channelRepository.listByIds(java.util.Set.of(7))).thenReturn(List.of(channelEntity));

        List<LogEntity> result = repository.searchLogs(criteria, 0, 20, true, false);

        assertThat(result).singleElement().extracting(LogEntity::getChannelName)
                .isEqualTo("primary-channel");
    }

    @Test
    void logWriteFailureDoesNotEscapeToMainBusiness() {
        ObjectProvider<LogMapper> mapperProvider = mock(ObjectProvider.class);
        ClickHouseLogStore clickHouseLogStore = mock(ClickHouseLogStore.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        RequestIdGenerator requestIdGenerator = mock(RequestIdGenerator.class);
        LogRepository repository = new LogRepository(
                mapperProvider, clickHouseLogStore, channelRepository, requestIdGenerator
        );
        LogEntity logEntity = new LogEntity();
        logEntity.setType(2);
        logEntity.setRequestId("req-1");
        when(clickHouseLogStore.isEnabled()).thenReturn(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("unavailable"))
                .when(clickHouseLogStore).insert(logEntity);

        assertThatCode(() -> repository.insert(logEntity)).doesNotThrowAnyException();
        verify(clickHouseLogStore).insert(logEntity);
    }

    @Test
    void insertGeneratesMissingRequestIdBeforeClickHouseWrite() {
        ObjectProvider<LogMapper> mapperProvider = mock(ObjectProvider.class);
        ClickHouseLogStore clickHouseLogStore = mock(ClickHouseLogStore.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        RequestIdGenerator requestIdGenerator = mock(RequestIdGenerator.class);
        LogRepository repository = new LogRepository(
                mapperProvider, clickHouseLogStore, channelRepository, requestIdGenerator
        );
        LogEntity logEntity = new LogEntity();
        when(clickHouseLogStore.isEnabled()).thenReturn(true);
        when(requestIdGenerator.generate()).thenReturn("generated-request-id");

        repository.insert(logEntity);

        assertThat(logEntity.getRequestId()).isEqualTo("generated-request-id");
        verify(clickHouseLogStore).insert(logEntity);
    }
}
