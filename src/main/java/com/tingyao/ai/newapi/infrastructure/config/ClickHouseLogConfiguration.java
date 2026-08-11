package com.tingyao.ai.newapi.infrastructure.config;

import com.tingyao.ai.newapi.bootstrap.config.ClickHouseLogProperties;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse.ClickHouseLogClient;
import com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse.ClickHouseLogJdbcUrlNormalizer;
import com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse.ClickHouseLogSchemaManager;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class ClickHouseLogConfiguration {

    private static final Logger log = LoggerFactory.getLogger(ClickHouseLogConfiguration.class);

    @Bean(destroyMethod = "close")
    public ClickHouseLogClient clickHouseLogClient(ClickHouseLogProperties properties,
                                                   NewApiProperties newApiProperties) {
        if (!properties.isConfigured()) {
            log.info("ClickHouse log datasource is disabled; MySQL log storage remains active");
            return ClickHouseLogClient.disabled();
        }

        HikariDataSource dataSource = new HikariDataSource(buildPoolConfig(properties));
        try {
            // 配置独立库后先验证连接，失败直接阻断启动。
            JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
            jdbcTemplate.setQueryTimeout(normalizePositive(properties.getQueryTimeoutSeconds(), 30));
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            // 对齐 Go：只有 Master 节点负责 DDL 与 TTL。
            if (newApiProperties.getSystemTask().isMasterNode()) {
                new ClickHouseLogSchemaManager(jdbcTemplate).synchronize(properties.normalizedTtlDays());
            }
            log.info("ClickHouse log datasource initialized, masterNode={}, ttlDays={}",
                    newApiProperties.getSystemTask().isMasterNode(), properties.normalizedTtlDays());
            return ClickHouseLogClient.enabled(dataSource, jdbcTemplate);
        } catch (RuntimeException exception) {
            dataSource.close();
            throw new IllegalStateException("ClickHouse log datasource initialization failed", exception);
        }
    }

    private HikariConfig buildPoolConfig(ClickHouseLogProperties properties) {
        int maximumPoolSize = normalizePositive(properties.getMaximumPoolSize(), 20);
        int minimumIdle = Math.max(0, Math.min(properties.getMinimumIdle(), maximumPoolSize));
        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setPoolName("newapi-clickhouse-log");
        hikariConfig.setDriverClassName("com.clickhouse.jdbc.ClickHouseDriver");
        hikariConfig.setJdbcUrl(ClickHouseLogJdbcUrlNormalizer.normalize(properties.getUrl()));
        hikariConfig.setUsername(properties.getUsername());
        hikariConfig.setPassword(properties.getPassword());
        hikariConfig.setMinimumIdle(minimumIdle);
        hikariConfig.setMaximumPoolSize(maximumPoolSize);
        hikariConfig.setConnectionTimeout(Math.max(properties.getConnectionTimeoutMillis(), 250L));
        hikariConfig.setMaxLifetime(Math.max(properties.getMaximumLifetimeMillis(), 30_000L));
        hikariConfig.setInitializationFailTimeout(Math.max(properties.getConnectionTimeoutMillis(), 1L));
        return hikariConfig;
    }

    private int normalizePositive(int value, int defaultValue) {
        return value > 0 ? value : defaultValue;
    }
}
