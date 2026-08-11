package com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClickHouseLogJdbcUrlNormalizerTest {

    @Test
    void normalizesSupportedGoStyleUrls() {
        assertThat(ClickHouseLogJdbcUrlNormalizer.normalize("clickhouse://localhost:8123/logs"))
                .isEqualTo("jdbc:clickhouse://localhost:8123/logs");
        assertThat(ClickHouseLogJdbcUrlNormalizer.normalize("http://localhost:8123/logs"))
                .isEqualTo("jdbc:clickhouse:http://localhost:8123/logs");
        assertThat(ClickHouseLogJdbcUrlNormalizer.normalize("https://localhost:8443/logs"))
                .isEqualTo("jdbc:clickhouse:https://localhost:8443/logs");
    }

    @Test
    void preservesJdbcUrls() {
        assertThat(ClickHouseLogJdbcUrlNormalizer.normalize("jdbc:clickhouse://localhost:8123/logs"))
                .isEqualTo("jdbc:clickhouse://localhost:8123/logs");
        assertThat(ClickHouseLogJdbcUrlNormalizer.normalize("jdbc:ch:https://localhost:8443/logs"))
                .isEqualTo("jdbc:ch:https://localhost:8443/logs");
    }

    @Test
    void rejectsNativeTcpUrl() {
        assertThatThrownBy(() -> ClickHouseLogJdbcUrlNormalizer.normalize("tcp://localhost:9000/logs"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not support tcp");
    }
}
