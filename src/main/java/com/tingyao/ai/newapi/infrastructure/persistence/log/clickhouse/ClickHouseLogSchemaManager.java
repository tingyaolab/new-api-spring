package com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse;

import org.springframework.jdbc.core.JdbcOperations;

import java.util.List;
import java.util.Locale;

public class ClickHouseLogSchemaManager {

    private static final String CREATE_TABLE_SQL = """
            CREATE TABLE IF NOT EXISTS logs (
                id Int64 DEFAULT 0,
                user_id Int32 DEFAULT 0,
                created_at Int64 DEFAULT 0,
                type Int32 DEFAULT 0,
                content String DEFAULT '',
                username String DEFAULT '',
                token_name String DEFAULT '',
                model_name String DEFAULT '',
                quota Int32 DEFAULT 0,
                prompt_tokens Int32 DEFAULT 0,
                completion_tokens Int32 DEFAULT 0,
                use_time Int32 DEFAULT 0,
                is_stream UInt8 DEFAULT 0,
                channel_id Int32 DEFAULT 0,
                token_id Int32 DEFAULT 0,
                `group` String DEFAULT '',
                ip String DEFAULT '',
                request_id String DEFAULT '',
                upstream_request_id String DEFAULT '',
                other String DEFAULT ''
            )
            ENGINE = MergeTree()
            PARTITION BY toYYYYMM(toDateTime(created_at))
            ORDER BY (created_at, request_id)%s
            """;

    private final JdbcOperations jdbcOperations;

    public ClickHouseLogSchemaManager(JdbcOperations jdbcOperations) {
        this.jdbcOperations = jdbcOperations;
    }

    /** 幂等创建日志表并同步 TTL */
    public void synchronize(int ttlDays) {
        int normalizedTtlDays = Math.max(ttlDays, 0);
        jdbcOperations.execute(createTableSql(normalizedTtlDays));
        synchronizeTtl(normalizedTtlDays);
    }

    String createTableSql(int ttlDays) {
        String ttlClause = ttlDays <= 0 ? "" : "\nTTL " + ttlExpression(ttlDays);
        return CREATE_TABLE_SQL.formatted(ttlClause);
    }

    private void synchronizeTtl(int ttlDays) {
        // 正数总是覆盖现有 TTL，确保配置变更生效。
        if (ttlDays > 0) {
            jdbcOperations.execute("ALTER TABLE logs MODIFY TTL " + ttlExpression(ttlDays));
            return;
        }
        if (tableHasTtl()) {
            jdbcOperations.execute("ALTER TABLE logs REMOVE TTL");
        }
    }

    private boolean tableHasTtl() {
        // 无 TTL 时避免执行不必要的 REMOVE TTL。
        List<String> statements = jdbcOperations.query(
                "SHOW CREATE TABLE logs",
                (resultSet, rowNum) -> resultSet.getString(1)
        );
        if (statements.isEmpty() || statements.getFirst() == null) {
            return false;
        }
        String upperStatement = statements.getFirst().toUpperCase(Locale.ROOT);
        return upperStatement.contains("\nTTL ") || upperStatement.contains(" TTL ");
    }

    private String ttlExpression(int ttlDays) {
        return "toDateTime(created_at) + INTERVAL " + ttlDays + " DAY DELETE";
    }
}
