package com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClickHouseLogSchemaManagerTest {

    @Test
    void createTableUsesSourceAlignedEnginePartitionOrderAndTtl() {
        ClickHouseLogSchemaManager manager = new ClickHouseLogSchemaManager(mock(JdbcOperations.class));

        String sql = manager.createTableSql(30);

        assertThat(sql)
                .contains("ENGINE = MergeTree()")
                .contains("PARTITION BY toYYYYMM(toDateTime(created_at))")
                .contains("ORDER BY (created_at, request_id)")
                .contains("TTL toDateTime(created_at) + INTERVAL 30 DAY DELETE");
    }

    @Test
    void removesExistingTtlWhenConfiguredDaysAreZero() {
        JdbcOperations jdbcOperations = mock(JdbcOperations.class);
        when(jdbcOperations.query(eq("SHOW CREATE TABLE logs"), any(RowMapper.class)))
                .thenReturn(List.of("CREATE TABLE logs (...) TTL toDateTime(created_at)"));
        ClickHouseLogSchemaManager manager = new ClickHouseLogSchemaManager(jdbcOperations);

        manager.synchronize(0);

        verify(jdbcOperations).execute("ALTER TABLE logs REMOVE TTL");
    }
}
