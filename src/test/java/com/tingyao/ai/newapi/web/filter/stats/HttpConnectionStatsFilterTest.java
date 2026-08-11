package com.tingyao.ai.newapi.web.filter.stats;

import com.tingyao.ai.newapi.support.status.HttpConnectionStats;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpConnectionStatsFilterTest {

    @Test
    void excludesApiAndLegacyDashboardPaths() {
        HttpConnectionStatsFilter filter = new HttpConnectionStatsFilter(new HttpConnectionStats());

        assertThat(filter.shouldNotFilter(request("/api/status/test"))).isTrue();
        assertThat(filter.shouldNotFilter(request("/dashboard/billing/usage"))).isTrue();
        assertThat(filter.shouldNotFilter(request("/v1/dashboard/billing/usage"))).isTrue();
        assertThat(filter.shouldNotFilter(request("/v1/chat/completions"))).isFalse();
    }

    @Test
    void countsRelayRequestOnlyWhileFilterChainIsRunning() throws Exception {
        HttpConnectionStats stats = new HttpConnectionStats();
        HttpConnectionStatsFilter filter = new HttpConnectionStatsFilter(stats);

        filter.doFilterInternal(request("/v1/chat/completions"), new MockHttpServletResponse(),
                (request, response) -> assertThat(stats.getActiveConnections()).isEqualTo(1L));

        assertThat(stats.getActiveConnections()).isZero();
    }

    @Test
    void keepsAsyncRelayCountUntilStreamingRequestCompletes() throws Exception {
        HttpConnectionStats stats = new HttpConnectionStats();
        HttpConnectionStatsFilter filter = new HttpConnectionStatsFilter(stats);
        MockHttpServletRequest request = request("/v1/chat/completions");
        request.setAsyncSupported(true);

        filter.doFilterInternal(request, new MockHttpServletResponse(),
                (servletRequest, response) -> servletRequest.startAsync());

        assertThat(stats.getActiveConnections()).isEqualTo(1L);
        request.getAsyncContext().complete();
        assertThat(stats.getActiveConnections()).isZero();
    }

    @Test
    void releasesConnectionCountWhenDownstreamFails() {
        HttpConnectionStats stats = new HttpConnectionStats();
        HttpConnectionStatsFilter filter = new HttpConnectionStatsFilter(stats);

        assertThatThrownBy(() -> filter.doFilterInternal(
                request("/v1/chat/completions"),
                new MockHttpServletResponse(),
                (request, response) -> {
                    throw new ServletException("downstream failed");
                }))
                .isInstanceOf(ServletException.class);
        assertThat(stats.getActiveConnections()).isZero();
    }

    private MockHttpServletRequest request(String path) {
        return new MockHttpServletRequest("GET", path);
    }
}
