package com.tingyao.ai.newapi.domain.uptime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeGroupResult;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeKumaGroupConfig;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeMonitor;
import com.tingyao.ai.newapi.infrastructure.integration.uptime.UptimeKumaHttpClient;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UptimeKumaServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private UptimeKumaSettingsResolver settingsResolver;
    private UptimeKumaHttpClient httpClient;
    private UptimeKumaService service;

    @BeforeEach
    void setUp() {
        settingsResolver = mock(UptimeKumaSettingsResolver.class);
        httpClient = mock(UptimeKumaHttpClient.class);
        service = new UptimeKumaService(settingsResolver, httpClient);
    }

    @Test
    void returnsEmptyListWithoutGroups() {
        when(settingsResolver.resolve()).thenReturn(List.of());

        assertThat(service.getStatus()).isEmpty();
        verifyNoInteractions(httpClient);
    }

    @Test
    void mapsSingleGroupUsingRawUptimeAndFirstHeartbeat() throws Exception {
        UptimeKumaGroupConfig group = group("Core", "http://status.local/", "main");
        when(settingsResolver.resolve()).thenReturn(List.of(group));
        when(httpClient.getJson("http://status.local/api/status-page/main"))
                .thenReturn(completedJson("{\"publicGroupList\":["
                        + "{\"name\":\"Services\",\"monitorList\":[{\"id\":1,\"name\":\"API\"}]},"
                        + "{\"name\":\"\",\"monitorList\":[{\"id\":2,\"name\":\"DB\"}]}]}"));
        when(httpClient.getJson("http://status.local/api/status-page/heartbeat/main"))
                .thenReturn(completedJson("{\"uptimeList\":{\"1_24\":0.9995},"
                        + "\"heartbeatList\":{\"1\":[{\"status\":1},{\"status\":0}]}}"));

        List<UptimeGroupResult> results = service.getStatus();

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getCategoryName()).isEqualTo("Core");
        assertThat(results.get(0).getMonitors()).hasSize(2);
        UptimeMonitor apiMonitor = results.get(0).getMonitors().get(0);
        assertThat(apiMonitor.getName()).isEqualTo("API");
        assertThat(apiMonitor.getUptime()).isEqualTo(0.9995D);
        assertThat(apiMonitor.getStatus()).isEqualTo(1);
        assertThat(apiMonitor.getGroup()).isEqualTo("Services");
        UptimeMonitor dbMonitor = results.get(0).getMonitors().get(1);
        assertThat(dbMonitor.getUptime()).isZero();
        assertThat(dbMonitor.getStatus()).isZero();
        assertThat(dbMonitor.getGroup()).isNull();
    }

    @Test
    void preservesGroupOrderWhenOneGroupFails() throws Exception {
        UptimeKumaGroupConfig healthy = group("Healthy", "https://one.example", "one");
        UptimeKumaGroupConfig failed = group("Failed", "https://two.example", "two");
        when(settingsResolver.resolve()).thenReturn(List.of(healthy, failed));
        stubSuccessfulEmptyGroup(healthy);
        when(httpClient.getJson("https://two.example/api/status-page/two"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("unavailable")));
        when(httpClient.getJson("https://two.example/api/status-page/heartbeat/two"))
                .thenReturn(completedJson("{}"));

        List<UptimeGroupResult> results = service.getStatus();

        assertThat(results).extracting(UptimeGroupResult::getCategoryName)
                .containsExactly("Healthy", "Failed");
        assertThat(results.get(1).getMonitors()).isEmpty();
    }

    @Test
    void returnsAllGroupShellsWhenEveryUpstreamFails() {
        UptimeKumaGroupConfig first = group("First", "https://one.example", "one");
        UptimeKumaGroupConfig second = group("Second", "https://two.example", "two");
        when(settingsResolver.resolve()).thenReturn(List.of(first, second));
        stubFailedGroup(first);
        stubFailedGroup(second);

        List<UptimeGroupResult> results = service.getStatus();

        assertThat(results).extracting(UptimeGroupResult::getCategoryName)
                .containsExactly("First", "Second");
        assertThat(results).allSatisfy(result -> assertThat(result.getMonitors()).isEmpty());
    }

    @Test
    void incompleteGroupConfigurationDoesNotCallUpstream() {
        when(settingsResolver.resolve()).thenReturn(List.of(group("Broken", "", "slug")));

        List<UptimeGroupResult> results = service.getStatus();

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getMonitors()).isEmpty();
        verifyNoInteractions(httpClient);
    }

    private void stubSuccessfulEmptyGroup(UptimeKumaGroupConfig group) throws Exception {
        String baseUrl = group.getUrl();
        when(httpClient.getJson(baseUrl + "/api/status-page/" + group.getSlug()))
                .thenReturn(completedJson("{\"publicGroupList\":[]}"));
        when(httpClient.getJson(baseUrl + "/api/status-page/heartbeat/" + group.getSlug()))
                .thenReturn(completedJson("{}"));
    }

    private void stubFailedGroup(UptimeKumaGroupConfig group) {
        when(httpClient.getJson(group.getUrl() + "/api/status-page/" + group.getSlug()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("failed")));
        when(httpClient.getJson(group.getUrl() + "/api/status-page/heartbeat/" + group.getSlug()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("failed")));
    }

    private CompletableFuture<JsonNode> completedJson(String json) throws Exception {
        return CompletableFuture.completedFuture(objectMapper.readTree(json));
    }

    private UptimeKumaGroupConfig group(String categoryName, String url, String slug) {
        return new UptimeKumaGroupConfig(url, slug, categoryName);
    }
}
