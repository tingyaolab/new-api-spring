package com.tingyao.ai.newapi.domain.usage;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.usage.model.UsageAccountingBatch;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UsageAccountingWriteServiceTest {

    @Test
    void enabledModeBuffersOnlyNonCriticalCounters() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("BatchUpdateEnabled")).thenReturn(Optional.of("true"));
        UsageAccountingBuffer buffer = new UsageAccountingBuffer();
        UserRepository userRepository = mock(UserRepository.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        UsageAccountingWriteService service = new UsageAccountingWriteService(
                optionService, buffer, userRepository, channelRepository);

        service.record(1, 10, 25);

        UsageAccountingBatch batch = buffer.drain();
        assertThat(batch.getUserRequestCounts()).containsEntry(1, 1L);
        assertThat(batch.getChannelUsedQuotas()).containsEntry(10, 25L);
        verify(userRepository, never()).increaseRequestCount(1, 1L);
        verify(channelRepository, never()).increaseUsedQuota(10, 25L);
    }

    @Test
    void disabledModeKeepsImmediateDatabaseUpdates() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("BatchUpdateEnabled")).thenReturn(Optional.of("false"));
        UsageAccountingBuffer buffer = new UsageAccountingBuffer();
        UserRepository userRepository = mock(UserRepository.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        when(userRepository.increaseRequestCount(1, 1L)).thenReturn(true);
        when(channelRepository.increaseUsedQuota(10, 25L)).thenReturn(true);
        UsageAccountingWriteService service = new UsageAccountingWriteService(
                optionService, buffer, userRepository, channelRepository);

        service.record(1, 10, 25);

        verify(userRepository).increaseRequestCount(1, 1L);
        verify(channelRepository).increaseUsedQuota(10, 25L);
        assertThat(buffer.drain().isEmpty()).isTrue();
    }
}
