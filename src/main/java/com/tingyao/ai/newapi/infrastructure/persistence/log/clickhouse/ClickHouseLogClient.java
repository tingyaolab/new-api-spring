package com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.jdbc.core.JdbcOperations;

public class ClickHouseLogClient implements AutoCloseable {

    private final HikariDataSource dataSource;
    private final JdbcOperations jdbcOperations;

    private ClickHouseLogClient(HikariDataSource dataSource, JdbcOperations jdbcOperations) {
        this.dataSource = dataSource;
        this.jdbcOperations = jdbcOperations;
    }

    public static ClickHouseLogClient disabled() {
        return new ClickHouseLogClient(null, null);
    }

    public static ClickHouseLogClient enabled(HikariDataSource dataSource, JdbcOperations jdbcOperations) {
        return new ClickHouseLogClient(dataSource, jdbcOperations);
    }

    public boolean isEnabled() {
        return jdbcOperations != null;
    }

    public JdbcOperations operations() {
        if (jdbcOperations == null) {
            throw new IllegalStateException("ClickHouse log datasource is not enabled");
        }
        return jdbcOperations;
    }

    @Override
    public void close() {
        if (dataSource != null) {
            dataSource.close();
        }
    }
}
