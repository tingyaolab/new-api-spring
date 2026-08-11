package com.tingyao.ai.newapi.support.status;

import com.tingyao.ai.newapi.support.status.model.StatusTestResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StatusTestServiceTest {

    @Test
    void returnsActiveConnectionsAfterSuccessfulDatabasePing() {
        DatabaseStatusProbe databaseStatusProbe = mock(DatabaseStatusProbe.class);
        HttpConnectionStats httpConnectionStats = mock(HttpConnectionStats.class);
        when(databaseStatusProbe.ping()).thenReturn(true);
        when(httpConnectionStats.getActiveConnections()).thenReturn(4L);

        StatusTestResult result = new StatusTestService(databaseStatusProbe, httpConnectionStats).testStatus();

        assertThat(result.isDatabaseAvailable()).isTrue();
        assertThat(result.getActiveConnections()).isEqualTo(4L);
    }

    @Test
    void skipsHttpStatsWhenDatabasePingFails() {
        DatabaseStatusProbe databaseStatusProbe = mock(DatabaseStatusProbe.class);
        HttpConnectionStats httpConnectionStats = mock(HttpConnectionStats.class);
        when(databaseStatusProbe.ping()).thenReturn(false);

        StatusTestResult result = new StatusTestService(databaseStatusProbe, httpConnectionStats).testStatus();

        assertThat(result.isDatabaseAvailable()).isFalse();
        verifyNoInteractions(httpConnectionStats);
    }
}
