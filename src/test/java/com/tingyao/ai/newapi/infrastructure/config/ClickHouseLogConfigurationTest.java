package com.tingyao.ai.newapi.infrastructure.config;

import com.tingyao.ai.newapi.bootstrap.config.ClickHouseLogProperties;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.infrastructure.persistence.log.clickhouse.ClickHouseLogClient;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ClickHouseLogConfigurationTest {

    private final ClickHouseLogConfiguration configuration = new ClickHouseLogConfiguration();

    @Test
    void emptyUrlKeepsClickHouseDisabled() {
        ClickHouseLogClient client = configuration.clickHouseLogClient(
                new ClickHouseLogProperties(),
                new NewApiProperties()
        );

        assertThat(client.isEnabled()).isFalse();
    }

    @Test
    void nativeTcpUrlFailsExplicitlyWithoutFallback() {
        ClickHouseLogProperties properties = new ClickHouseLogProperties();
        properties.setUrl("tcp://localhost:9000/logs");

        assertThatThrownBy(() -> configuration.clickHouseLogClient(properties, new NewApiProperties()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("does not support tcp");
    }
}
