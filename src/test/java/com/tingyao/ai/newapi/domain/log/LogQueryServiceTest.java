package com.tingyao.ai.newapi.domain.log;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.web.dto.log.UsageLogView;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LogQueryServiceTest {

    @Test
    void listAdminLogsUsesLikePatternAndChannelName() {
        LogRepository logRepository = mock(LogRepository.class);
        UsageLogViewConverter converter = mock(UsageLogViewConverter.class);
        LogQueryService service = new LogQueryService(logRepository, converter);
        LogSearchRequest request = request();
        request.setModelName("%gpt_4%");
        request.setUsername("alice");
        LogEntity logEntity = new LogEntity();
        UsageLogView view = mock(UsageLogView.class);
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        when(logRepository.countLogs(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(false))).thenReturn(1L);
        when(logRepository.searchLogs(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(0),
                org.mockito.ArgumentMatchers.eq(20), org.mockito.ArgumentMatchers.eq(true),
                org.mockito.ArgumentMatchers.eq(false))).thenReturn(List.of(logEntity));
        when(converter.toAdminView(logEntity)).thenReturn(view);

        var result = service.listAdminLogs(request);

        ArgumentCaptor<LogSearchCriteria> criteriaCaptor = ArgumentCaptor.forClass(LogSearchCriteria.class);
        verify(logRepository).countLogs(criteriaCaptor.capture(), org.mockito.ArgumentMatchers.eq(false));
        LogSearchCriteria criteria = criteriaCaptor.getValue();
        assertThat(criteria.getModelNamePattern()).isEqualTo("%gpt!_4%");
        assertThat(criteria.getUsername()).isEqualTo("alice");
        assertThat(result.getItems()).containsExactly(view);
    }

    @Test
    void listUserLogsForcesUserId() {
        LogRepository logRepository = mock(LogRepository.class);
        UsageLogViewConverter converter = mock(UsageLogViewConverter.class);
        LogQueryService service = new LogQueryService(logRepository, converter);
        LogSearchRequest request = request();
        LogEntity logEntity = new LogEntity();
        UsageLogView view = mock(UsageLogView.class);
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        when(logRepository.searchLogs(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(0),
                org.mockito.ArgumentMatchers.eq(20), org.mockito.ArgumentMatchers.eq(false),
                org.mockito.ArgumentMatchers.eq(true))).thenReturn(List.of(logEntity));
        when(converter.toUserView(logEntity)).thenReturn(view);

        var result = service.listUserLogs(7, request);

        ArgumentCaptor<LogSearchCriteria> criteriaCaptor = ArgumentCaptor.forClass(LogSearchCriteria.class);
        verify(logRepository).countLogs(criteriaCaptor.capture(), org.mockito.ArgumentMatchers.eq(true));
        assertThat(criteriaCaptor.getValue().getUserId()).isEqualTo(7);
        assertThat(result.getItems()).containsExactly(view);
    }

    @Test
    void invalidLikePatternIsRejected() {
        LogRepository logRepository = mock(LogRepository.class);
        UsageLogViewConverter converter = mock(UsageLogViewConverter.class);
        LogQueryService service = new LogQueryService(logRepository, converter);
        LogSearchRequest request = request();
        request.setModelName("%%");
        when(logRepository.isPersistenceAvailable()).thenReturn(true);

        assertThatThrownBy(() -> service.listAdminLogs(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("consecutive percent");
    }

    private LogSearchRequest request() {
        LogSearchRequest request = new LogSearchRequest();
        request.setPage(1);
        request.setPageSize(20);
        request.setLogType(2);
        request.setStartTimestamp(100L);
        request.setEndTimestamp(200L);
        request.setTokenName("default-key");
        request.setLogGroup("default");
        return request;
    }
}
