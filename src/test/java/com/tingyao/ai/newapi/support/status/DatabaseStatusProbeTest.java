package com.tingyao.ai.newapi.support.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatabaseStatusProbeTest {

    @Test
    void springContextUsesTheProductionConstructor() {
        new ApplicationContextRunner()
                .withBean(DataSource.class, () -> mock(DataSource.class))
                .withBean(DatabaseStatusProbe.class)
                .run(context -> assertThat(context).hasSingleBean(DatabaseStatusProbe.class));
    }

    @Test
    void cachesSuccessfulPingForTenSeconds() throws Exception {
        ObjectProvider<DataSource> provider = providerWithValidConnection();
        DataSource dataSource = provider.getIfAvailable();
        AtomicLong currentNanos = new AtomicLong(100L);
        DatabaseStatusProbe probe = new DatabaseStatusProbe(provider, currentNanos::get);

        assertThat(probe.ping()).isTrue();
        currentNanos.addAndGet(TimeUnit.SECONDS.toNanos(9));
        assertThat(probe.ping()).isTrue();

        verify(dataSource, times(1)).getConnection();
    }

    @Test
    void pingsAgainWhenSuccessCacheExpires() throws Exception {
        ObjectProvider<DataSource> provider = providerWithValidConnection();
        DataSource dataSource = provider.getIfAvailable();
        AtomicLong currentNanos = new AtomicLong(100L);
        DatabaseStatusProbe probe = new DatabaseStatusProbe(provider, currentNanos::get);

        assertThat(probe.ping()).isTrue();
        currentNanos.addAndGet(TimeUnit.SECONDS.toNanos(10));
        assertThat(probe.ping()).isTrue();

        verify(dataSource, times(2)).getConnection();
    }

    @Test
    void doesNotCacheFailedPing() throws Exception {
        ObjectProvider<DataSource> provider = mock(ObjectProvider.class);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(provider.getIfAvailable()).thenReturn(dataSource);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(5)).thenReturn(false);
        DatabaseStatusProbe probe = new DatabaseStatusProbe(provider, () -> 100L);

        assertThat(probe.ping()).isFalse();
        assertThat(probe.ping()).isFalse();

        verify(dataSource, times(2)).getConnection();
    }

    @Test
    void reportsUnavailableWhenDatasourceIsMissing() {
        ObjectProvider<DataSource> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);

        DatabaseStatusProbe probe = new DatabaseStatusProbe(provider, () -> 100L);

        assertThat(probe.ping()).isFalse();
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<DataSource> providerWithValidConnection() throws Exception {
        ObjectProvider<DataSource> provider = mock(ObjectProvider.class);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(provider.getIfAvailable()).thenReturn(dataSource);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(5)).thenReturn(true);
        return provider;
    }
}
