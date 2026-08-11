package com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse;

import com.tingyao.ai.newapi.domain.log.LogSearchCriteria;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClickHouseLogStoreTest {

    @Test
    void convertsMySqlEscapingToClickHouseEscaping() {
        ClickHouseLogStore store = new ClickHouseLogStore(ClickHouseLogClient.disabled());

        assertThat(store.toClickHouseLikePattern("%gpt!_4%"))
                .isEqualTo("%gpt\\_4%");
        assertThat(store.toClickHouseLikePattern("%a!!b!_c%"))
                .isEqualTo("%a!b\\_c%");
    }

    @Test
    void searchUsesClickHouseOrderAndNoMysqlEscapeClause() {
        JdbcOperations jdbcOperations = mock(JdbcOperations.class);
        ClickHouseLogClient client = mock(ClickHouseLogClient.class);
        when(client.operations()).thenReturn(jdbcOperations);
        when(jdbcOperations.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of());
        ClickHouseLogStore store = new ClickHouseLogStore(client);
        LogSearchCriteria criteria = new LogSearchCriteria();
        criteria.setModelNamePattern("%gpt!_4%");

        store.searchLogs(criteria, 20, 10);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcOperations).query(sqlCaptor.capture(), any(RowMapper.class), any(Object[].class));
        assertThat(sqlCaptor.getValue())
                .contains("l.model_name LIKE ?")
                .contains("ORDER BY l.created_at DESC, l.request_id DESC")
                .doesNotContain("ESCAPE '!'");
    }

    @Test
    void deleteUsesSingleSynchronousMutation() {
        JdbcOperations jdbcOperations = mock(JdbcOperations.class);
        ClickHouseLogClient client = mock(ClickHouseLogClient.class);
        when(client.operations()).thenReturn(jdbcOperations);
        when(jdbcOperations.queryForObject(anyString(), any(Class.class), any(Object[].class)))
                .thenReturn(12L);
        ClickHouseLogStore store = new ClickHouseLogStore(client);

        int deleted = store.deleteBefore(1000L);

        assertThat(deleted).isEqualTo(12);
        verify(jdbcOperations).update(
                "ALTER TABLE logs DELETE WHERE created_at < ? SETTINGS mutations_sync = 1",
                1000L
        );
    }
}
