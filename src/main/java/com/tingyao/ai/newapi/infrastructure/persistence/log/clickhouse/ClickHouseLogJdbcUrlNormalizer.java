package com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse;

public final class ClickHouseLogJdbcUrlNormalizer {

    private static final String JDBC_CLICKHOUSE_PREFIX = "jdbc:clickhouse:";
    private static final String JDBC_CH_PREFIX = "jdbc:ch:";

    private ClickHouseLogJdbcUrlNormalizer() {
    }

    /** 将受支持的 Go 风格地址转成 JDBC 地址 */
    public static String normalize(String sourceUrl) {
        if (sourceUrl == null || sourceUrl.isBlank()) {
            throw new IllegalArgumentException("ClickHouse log datasource URL is required");
        }
        String normalizedUrl = sourceUrl.trim();
        if (normalizedUrl.startsWith(JDBC_CLICKHOUSE_PREFIX)
                || normalizedUrl.startsWith(JDBC_CH_PREFIX)) {
            return normalizedUrl;
        }
        if (normalizedUrl.startsWith("tcp://")) {
            throw new IllegalArgumentException("ClickHouse JDBC does not support tcp:// log datasource URLs");
        }
        if (normalizedUrl.startsWith("clickhouse://")) {
            return JDBC_CLICKHOUSE_PREFIX + normalizedUrl.substring("clickhouse:".length());
        }
        if (normalizedUrl.startsWith("http://") || normalizedUrl.startsWith("https://")) {
            return JDBC_CLICKHOUSE_PREFIX + normalizedUrl;
        }
        throw new IllegalArgumentException("Unsupported ClickHouse log datasource URL scheme");
    }
}
